package io.projectmagnest.saving.ui.sheet

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactoryKey
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.saving.domain.SavingInteractor
import io.projectmagnest.saving.domain.choices.CollectionName
import io.projectmagnest.saving.domain.choices.NameProblem
import io.projectmagnest.saving.domain.choices.NewCollectionResult
import io.projectmagnest.saving.domain.choices.SaveChoices
import io.projectmagnest.saving.domain.choices.SaveCollection
import io.projectmagnest.saving.domain.choices.SaveServer
import io.projectmagnest.saving.domain.draft.DraftImage
import io.projectmagnest.saving.domain.draft.DraftResult
import io.projectmagnest.saving.ui.SaveInto
import io.projectmagnest.saving.ui.crop.CropEditing
import io.projectmagnest.saving.ui.crop.CropHandle
import io.projectmagnest.uploadqueue.SaveQuality
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The sheet for shared images. It copies them the moment it opens, one after another, because the access can end with the window. Without a
 * server it copies nothing. However it is left without "Save", its copies are deleted: a tap, or Android closing the window. Only a killed
 * process keeps them, and the sheet that Android then brings back finds them through the saved state.
 *
 * "Save" waits until every image is copied and a new collection exists, then hands everything to the upload queue at once.
 */
@AssistedInject
class SaveSheetViewModel(
    @Assisted private val savedState: SavedStateHandle,
    private val interactor: SavingInteractor,
) : BaseViewModel(),
    SaveSheetViewModelContract {

    @AssistedFactory
    @ViewModelAssistedFactoryKey(SaveSheetViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): SaveSheetViewModel = create(extras.createSavedStateHandle())
        fun create(savedState: SavedStateHandle): SaveSheetViewModel
    }

    /** What the user picked; before that, the last choice counts. */
    private data class Pick(val collectionId: String?)

    private data class State(
        val isConnected: Boolean? = null,
        val images: List<DraftResult?> = emptyList(),
        /** By the place of the image in the share. */
        val crops: Map<Int, CropRect> = emptyMap(),
        /** Places of the images whose frame the user has seen or taken away. */
        val decided: Set<Int> = emptySet(),
        val removed: Set<Int> = emptySet(),
        val cropping: CropEditing? = null,
        val isOpening: Boolean = true,
        val choices: SaveChoices? = null,
        /** The last choice when the sheet opened: the list must not change its order under the finger. */
        val lastCollectionId: String? = null,
        val server: SaveServer = SaveServer.UNKNOWN,
        val hasNoAnswer: Boolean = false,
        val pick: Pick? = null,
        val quality: SaveQuality? = null,
        val search: String = "",
        val newCollection: NewCollectionField? = null,
        val isSaving: Boolean = false,
        val isPhoneFull: Boolean = false,
        val saved: SaveSheetUxState.Saved? = null,
    ) : ViewModelState {
        private val known = choices ?: SaveChoices()

        /** A collection that was deleted meanwhile is not offered any more: then it is Unsorted. */
        val collection: SaveCollection? =
            (if (pick != null) pick.collectionId else lastCollectionId).let { id -> known.collections.find { it.id == id } }

        val effectiveQuality: SaveQuality =
            if (known.rules?.originalsAllowed == false) SaveQuality.COMPRESSED else quality ?: known.lastQuality

        val places: List<Int> get() = images.indices - removed

        val savable: List<DraftImage>
            get() = savableByPlace.values.toList()

        val savableByPlace: Map<Int, DraftImage>
            get() = places.mapNotNull { index ->
                val draft = (images[index] as? DraftResult.Ready)?.draft?.copy(crop = crops[index])
                draft?.takeIf { known.rules.problemOf(it.image, it.crop) == null }?.let { index to it }
            }.toMap()

        /** One image that is not copied yet: if it is a screenshot, the crop screen comes before the sheet. */
        private val isUndecided = isOpening && images.size <= 1 && images.firstOrNull() == null && isConnected != false

        private val isWaiting = server == SaveServer.UNREACHABLE || server == SaveServer.SIGNED_OUT || hasNoAnswer

        fun leaveCropping(crops: (CropEditing) -> Map<Int, CropRect>): State =
            if (cropping == null) this else copy(crops = crops(cropping), decided = decided + cropping.seen, cropping = null)

        fun toUxState(): SaveSheetUxState = when {
            saved != null -> saved
            isUndecided -> SaveSheetUxState.Opening
            isConnected == null -> SaveSheetUxState.Loading
            !isConnected -> SaveSheetUxState.NotConnected
            cropping != null -> SaveSheetUxState.Cropping(cropping.pages, cropping.currentPage)
            else -> SaveSheetUxState.Images(
                images = places.map { images[it].toSheetImage(known.rules, crops[it], isDecided = it in decided) },
                places = places,
                collections = picker(),
                quality = known.rules.let { rules ->
                    QualityChoice(effectiveQuality, rules?.originalsAllowed != false, rules?.maxSide, rules?.compressionQuality)
                },
                waiting = when {
                    server == SaveServer.SIGNED_OUT -> WaitingNote.SIGNED_OUT
                    isWaiting -> WaitingNote.SERVER_UNREACHABLE
                    else -> null
                },
                hasHeic = savable.any { it.image.format == ImageFormat.HEIC },
                hasAnimated = savable.any { it.image.isAnimated },
                isSaving = isSaving,
                isPhoneFull = isPhoneFull,
            )
        }

        private fun picker(): CollectionPicker {
            val hasSearch = known.collections.size > CollectionPicker.SEARCH_ABOVE
            val wanted = search.trim()
            val unsorted = CollectionRow(null, null, isSelected = newCollection == null && collection == null)
            val rows = known.inOrder(first = lastCollectionId)
                .filter { !hasSearch || it.name.contains(wanted, ignoreCase = true) }
                .map { CollectionRow(it.id, it.name, isSelected = newCollection == null && it.id == collection?.id) }
            return CollectionPicker(
                rows = if (hasSearch && wanted.isNotEmpty()) rows else listOf(unsorted) + rows,
                search = search.takeIf { hasSearch },
                newCollection = newCollection,
                canCreate = !isWaiting,
            )
        }
    }

    private val draft: String = savedState[DRAFT] ?: interactor.newDraft().also { savedState[DRAFT] = it }
    private var addresses: List<String>? = null
    private var copyJob: Job? = null

    private val mState = MutableStateFlow(State())

    override val uiState: StateFlow<SaveSheetUxState> = mState
        .map { it.toUxState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, mState.value.toUxState())

    override var uiCallbacks: SaveSheetViewModelContract.UiCallbacks? = null

    // region intents

    override fun onImagesShared(addresses: List<String>, into: SaveInto?) {
        if (this.addresses != null) return
        this.addresses = addresses
        mState.upd { copy(images = List(addresses.size) { null }) }
        viewModelScope.launch {
            delay(MOST_OPENING_TIME)
            mState.upd { copy(isOpening = false) }
        }
        viewModelScope.launch {
            val isConnected = interactor.isConnected()
            mState.upd { copy(isConnected = isConnected) }
            if (!isConnected) return@launch
            copyJob = viewModelScope.launch { copyAll(addresses) }
            launch { followChoices(into) }
            followServer()
        }
    }

    override fun onSearchChange(text: String) = mState.upd { copy(search = text) }

    override fun onCollectionPicked(id: String?) {
        if (mState.value.isSaving) return
        mState.upd { copy(pick = Pick(id), newCollection = null) }
    }

    override fun onNewCollection() {
        if (mState.value.isSaving) return
        // A search without a result is usually the name of the collection that is missing.
        mState.upd { copy(newCollection = NewCollectionField(search.trim().take(CollectionName.MAX_LENGTH)), search = "") }
    }

    override fun onNewCollectionNameChange(name: String) {
        if (mState.value.isSaving) return
        mState.upd { copy(newCollection = newCollection?.let { NewCollectionField(name.take(CollectionName.MAX_LENGTH)) }) }
    }

    override fun onNewCollectionDismissed() {
        if (mState.value.isSaving) return
        mState.upd { copy(newCollection = null) }
    }

    override fun onQualityPicked(quality: SaveQuality) {
        if (mState.value.isSaving) return
        mState.upd { copy(quality = quality) }
    }

    override fun onCrop(place: Int) {
        if (mState.value.isSaving) return
        mState.upd { copy(cropping = CropEditing.of(savableByPlace, crops, decided, place, isFirst = false)) }
    }

    override fun onUndoCrop(place: Int) {
        if (mState.value.isSaving) return
        mState.upd { copy(crops = crops - place, decided = decided + place) }
    }

    override fun onRemove(place: Int) {
        if (mState.value.isSaving) return
        mState.upd { copy(removed = removed + place) }
        // Nothing is left to save.
        if (mState.value.places.isEmpty()) uiCallbacks?.close()
    }

    override fun onFrameMove(handle: CropHandle, x: Float, y: Float) = mState.upd { copy(cropping = cropping?.moved(handle, x, y)) }

    override fun onCropPageShown(page: Int) = mState.upd { copy(cropping = cropping?.shown(page)) }

    override fun onWholeImage() = mState.upd { leaveCropping { it.withoutCurrent() } }

    override fun onCropDone() = mState.upd { leaveCropping { it.done() } }

    override fun onCropBack() {
        if (mState.value.cropping?.isFirst == true) uiCallbacks?.close() else mState.upd { copy(cropping = null) }
    }

    override fun onSave() {
        if (mState.value.isSaving || mState.value.saved != null || copyJob == null) return
        mState.value.newCollection?.let { field ->
            CollectionName.problemOf(field.name)?.let { return showNameProblem(it) }
        }
        mState.upd { copy(isSaving = true, isPhoneFull = false) }
        viewModelScope.launch {
            copyJob?.join()
            save()
            mState.upd { copy(isSaving = false) }
        }
    }

    override fun onCancel() {
        uiCallbacks?.close()
    }

    override fun onConnect() {
        uiCallbacks?.connect()
    }

    override fun onSeeUploads() {
        uiCallbacks?.seeUploads()
    }

    override fun onNotificationsAnswered() {
        interactor.onNotificationsAnswered()
        closeLater()
    }

    // endregion

    override fun onCleared() {
        interactor.discard(draft)
        super.onCleared()
    }

    private suspend fun save() {
        if (mState.value.savable.isEmpty()) return
        // Only once there is something to save: otherwise an empty collection would be left behind.
        mState.value.newCollection?.let { field -> if (!create(field.name)) return }
        val state = mState.value
        val images = state.savable
        if (!interactor.save(draft, images, state.collection, state.effectiveQuality)) return mState.upd { copy(isPhoneFull = true) }
        mState.upd { copy(saved = SaveSheetUxState.Saved(images.size, state.collection?.name)) }
        // The message must not go away below the question.
        if (interactor.shouldAskForNotifications()) uiCallbacks?.askForNotifications() ?: closeLater() else closeLater()
    }

    private fun closeLater() {
        viewModelScope.launch {
            delay(MESSAGE_TIME)
            uiCallbacks?.close()
        }
    }

    /** Afterwards the collection is an ordinary one that is picked: if saving fails, the next try does not create it again. */
    private suspend fun create(name: String): Boolean = when (val result = interactor.createCollection(name)) {
        is NewCollectionResult.Created -> {
            mState.upd {
                val known = choices ?: SaveChoices()
                val others = known.collections.filterNot { it.id == result.collection.id }
                copy(
                    choices = known.copy(collections = listOf(result.collection) + others),
                    pick = Pick(result.collection.id),
                    newCollection = null,
                )
            }
            true
        }
        is NewCollectionResult.Refused -> {
            showNameProblem(result.reason)
            // The list may be old: the collection with this name should be in it.
            if (result.reason == NameProblem.TAKEN) viewModelScope.launch { interactor.refresh() }
            false
        }
        NewCollectionResult.Unavailable -> {
            mState.upd { copy(newCollection = newCollection?.copy(problem = NewCollectionProblem.NoAnswer)) }
            false
        }
    }

    private fun showNameProblem(problem: NameProblem) =
        mState.upd { copy(newCollection = newCollection?.copy(problem = NewCollectionProblem.Name(problem))) }

    private suspend fun copyAll(addresses: List<String>) = addresses.forEachIndexed { index, address ->
        val result = interactor.copy(draft, index, address)
        mState.upd { copy(images = images.toMutableList().also { it[index] = result }) }
        val frame = (result as? DraftResult.Ready)?.draft?.frame ?: return@forEachIndexed
        if (addresses.size == 1) {
            // One screenshot: the user sees the frame before anything else (MOB-IMG-5).
            mState.upd { copy(cropping = CropEditing.of(savableByPlace, crops, decided, index, isFirst = true)) }
        } else if (frame.isSure) {
            mState.upd { copy(crops = crops + (index to frame.rect)) }
        }
    }

    private suspend fun followChoices(into: SaveInto?) = interactor.choices.collect { known ->
        mState.upd {
            // The first ones are what the last save left; later ones come from this sheet.
            when {
                choices != null -> copy(choices = known)
                into != null -> copy(
                    choices = known.knowing(into),
                    lastCollectionId = into.collectionId,
                    pick = pick ?: Pick(into.collectionId),
                )
                else -> copy(choices = known, lastCollectionId = known.lastCollectionId)
            }
        }
    }

    /** A new collection may be missing in what the phone remembers, until the server has answered. */
    private fun SaveChoices.knowing(into: SaveInto): SaveChoices {
        val id = into.collectionId ?: return this
        if (into.name == null || collections.any { it.id == id }) return this
        return copy(collections = listOf(SaveCollection(id, into.name)) + collections)
    }

    private suspend fun followServer() = interactor.server.collectLatest { server ->
        mState.upd { copy(server = server, hasNoAnswer = false) }
        if (server == SaveServer.ANSWERS && !interactor.refresh()) mState.upd { copy(hasNoAnswer = true) }
    }

    private companion object {
        const val DRAFT = "draft"
        val MESSAGE_TIME = 7.seconds

        /** A copy that takes longer is worth showing. */
        val MOST_OPENING_TIME = 400.milliseconds
    }
}
