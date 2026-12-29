package io.projectmagnest.item.ui.screen

import io.projectmagnest.editing.CompressQuestion
import io.projectmagnest.editing.SectionChooser
import io.projectmagnest.editing.SectionChooserIntents
import io.projectmagnest.editing.SectionChoosing
import io.projectmagnest.editing.CompressAsking
import kotlinx.coroutines.flow.drop
import io.projectmagnest.content.EditNotice
import io.projectmagnest.editing.CollectionRow
import io.projectmagnest.editing.CollectionPicker
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.ChangedContent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import io.projectmagnest.content.downloadName
import io.projectmagnest.item.domain.export.ExportImage
import io.projectmagnest.item.domain.export.SharedImage
import io.projectmagnest.item.domain.export.SaveFormat
import io.projectmagnest.content.StoredImageResult
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.TextField
import io.projectmagnest.content.texts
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
import io.projectmagnest.content.GridPlace
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ServerImage
import io.projectmagnest.item.domain.ItemInteractor
import io.projectmagnest.item.ui.api.ItemRoutes
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * One image full screen, and swiping through the grid it was opened from (MOB-LIB-7).
 *
 * The images are those the grid showed at that moment, in that order. A reload of the grid does not change them, so nothing jumps under
 * the user's finger. At both ends the server says what follows, a few images ahead. A deleted image leaves once the user has moved on.
 */
@AssistedInject
class ItemViewModel(
    @Assisted private val savedState: SavedStateHandle,
    private val interactor: ItemInteractor,
) : BaseViewModel(),
    ItemViewModelContract {

    @AssistedFactory
    @ViewModelAssistedFactoryKey(ItemViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): ItemViewModel = create(extras.createSavedStateHandle())
        fun create(savedState: SavedStateHandle): ItemViewModel
    }

    /**
     * @param ids in the order of the grid, the deleted ones included.
     * @param images what the grid knew.
     * @param details what the server said, for the images the user came near.
     * @param hasSections the collection the user came from has some.
     * @param knowsSections the server does.
     * @param isDetailWanted the user zoomed into the current image.
     * @param file the current image's own file.
     * @param saveFormat the choice in the open sheet "Save to phone"; `null` while it is closed.
     * @param trashing the image that is on its way to the trash: until another one is shown, it stays on screen.
     * @param compressing the image that is being compressed.
     * @param isKeeping "Keep original" of the current image is on its way, or did not work: [hasKeepFailed].
     * @param jumps see [ItemUxState.jumps].
     * @param attempt counts the user's wishes to try again.
     */
    private data class State(
        val ids: List<String>,
        val currentId: String,
        val images: Map<String, ServerImage> = emptyMap(),
        val details: Map<String, ImageDetails> = emptyMap(),
        val collectionName: String? = null,
        val hasSections: Boolean = false,
        val knowsSections: Boolean = false,
        val failure: ListFailure? = null,
        val contactTimes: Int = 0,
        val address: String? = null,
        val isDetailWanted: Boolean = false,
        val file: ItemFile? = null,
        val attempt: Int = 0,
        val areBarsShown: Boolean = true,
        val areDetailsOpen: Boolean = false,
        val saveFormat: SaveFormat? = null,
        val isPreparingShare: Boolean = false,
        val toShare: SharedImage? = null,
        val canEdit: Boolean = false,
        val trashing: String? = null,
        val compressing: String? = null,
        val isKeeping: Boolean = false,
        val hasKeepFailed: Boolean = false,
        val jumps: Int = 0,
        val isClosed: Boolean = false,
    ) : ViewModelState

    private data class Need(val currentId: String, val contactTimes: Int, val attempt: Int)

    private data class FileNeed(val id: String, val file: StoredFile?, val isAnimated: Boolean, val contactTimes: Int, val attempt: Int)

    private val grid: ImageGrid? = savedState.openedGrid()

    private var sharing: Job? = null

    private val mState = MutableStateFlow(startState())

    private val editing = TextsEditing(viewModelScope, savedState, interactor, canEdit = { mState.value.canEdit }, onSaved = ::keepTexts)

    private val choosing = CollectionChoosing(
        mState.value.currentId,
        viewModelScope,
        savedState,
        interactor,
        canEdit = { mState.value.canEdit },
        onChanged = ::keepMembership,
        onOutdated = { mState.upd { copy(attempt = attempt + 1) } },
    )

    private val asking = CompressAsking(viewModelScope, interactor)

    private val moving = SectionChoosing(viewModelScope, savedState, interactor, interactor::sections, onMove = ::moveToSection)
    override val sectionChooser: StateFlow<SectionChooser?> = moving.state
    override val sectionChooserIntents: SectionChooserIntents = moving

    override val uiState: StateFlow<ItemUxState> =
        combine(mState, interactor.changes, editing.state, choosing.state, asking.question, ::toUxState).stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            toUxState(mState.value, interactor.changes.value, editing.state.value, choosing.state.value, asking.question.value),
        )

    private fun startState(): State {
        val id = savedState.get<String>(CURRENT) ?: savedState.get<String>(ItemRoutes.ARG_ID).orEmpty()
        val areOpen = savedState.get<Boolean>(DETAILS) == true
        val opened = grid?.let { interactor.takeOpened(it, id) }
            ?: return State(listOf(id), id, areDetailsOpen = areOpen, hasSections = savedState[HAS_SECTIONS] ?: false)
        savedState[HAS_SECTIONS] = opened.hasSections
        return State(
            opened.images.map {
                it.id
            },
            id,
            opened.images.associateBy { it.id },
            collectionName = opened.name,
            hasSections = opened.hasSections,
            areDetailsOpen = areOpen,
        )
    }

    init {
        // Android closed the app over texts that were not saved: they are there again.
        editing.state.value.draft?.let { draft -> if (draft.id == mState.value.currentId) showDetails(true) else editing.onDiscarded() }
        viewModelScope.launch { interactor.source.collect { mState.upd { copy(address = it?.address) } } }
        // Not the one that was there before this screen.
        viewModelScope.launch { interactor.editNotice.drop(1).collect { onEditNotice(it?.notice) } }
        viewModelScope.launch { interactor.changes.map { it.compressed }.distinctUntilChanged().drop(1).collect(::onCompressed) }
        viewModelScope.launch {
            interactor.canEdit.collect {
                mState.upd { copy(canEdit = it) }
                moving.onCanEdit(it)
            }
        }
        viewModelScope.launch { interactor.knowsSections.collect { mState.upd { copy(knowsSections = it) } } }
        viewModelScope.launch {
            interactor.contact.collect {
                mState.upd { copy(contactTimes = it.times) }
                if (!it.isLost) {
                    editing.onServerReached()
                    choosing.onServerReached()
                }
            }
        }
        viewModelScope.launch {
            mState.map { Need(it.currentId, it.contactTimes, it.attempt) }.distinctUntilChanged().collectLatest { load(it.currentId) }
        }
        viewModelScope.launch { mState.map { it.fileNeed() }.distinctUntilChanged().collectLatest { if (it != null) loadFile(it) } }
    }

    private fun State.fileNeed(): FileNeed? {
        val isAnimated = image(currentId)?.animatedFormat != null
        if (!isAnimated && !isDetailWanted) return null
        return FileNeed(currentId, details[currentId]?.file, isAnimated, contactTimes, attempt)
    }

    private suspend fun loadFile(need: FileNeed) {
        if (mState.value.file !is ItemFile.Ready) mState.upd { copy(file = ItemFile.Loading) }
        val file = when (val result = interactor.stored(need.id, need.file)) {
            is StoredImageResult.Ready -> ItemFile.Ready(result.path.toString(), need.isAnimated)
            // Without its details the file cannot be asked for: they come, or they fail.
            is StoredImageResult.Failed -> if (need.file == null && mState.value.failure == null) ItemFile.Loading else ItemFile.Failed
        }
        if (file is ItemFile.Ready || mState.value.file !is ItemFile.Ready) mState.upd { copy(file = file) }
    }

    /** Always asks again: the image may have been deleted or moved since. */
    private suspend fun load(id: String) {
        val result = interactor.details(id, grid)
        keep(result)
        val failure = (result as? ImageDetailsResult.Failed)?.failure
        // Whoever waits for the file waited for these details.
        mState.upd { copy(failure = failure, file = if (failure != null && file == ItemFile.Loading) ItemFile.Failed else file) }
        if (grid == null || mState.value.failure.let { it != null && it != ListFailure.Gone }) return
        val ids = shownIds()
        val index = ids.indexOf(id)
        // A neighbour that is deleted leaves before the user gets there.
        listOf(index + 1, index - 1).mapNotNull(ids::getOrNull).filter {
            it !in mState.value.details
        }.forEach { keep(interactor.details(it, grid)) }
        extend(isForward = true)
        extend(isForward = false)
    }

    /** Asks for what follows the last image (or comes before the first), until enough lies ahead of the user. */
    private suspend fun extend(isForward: Boolean) {
        val passed = mutableSetOf<String>()
        while (true) {
            val ids = shownIds()
            val index = ids.indexOf(mState.value.currentId)
            if ((if (isForward) ids.lastIndex - index else index) >= AHEAD) return
            val fromEnd = if (isForward) ids.asReversed() else ids
            val edge = fromEnd.firstOrNull { it !in passed && it !in interactor.changes.value.gone } ?: return
            val details = when (val result = interactor.details(edge, grid).also(::keep)) {
                is ImageDetailsResult.Loaded -> result.details
                is ImageDetailsResult.Failed -> if (result.failure == ListFailure.Gone) continue else return
            }
            if (details.place == null) {
                // It was taken out of this grid: the one before it knows how the grid goes on.
                passed += edge
                continue
            }
            val next = (if (isForward) details.nextId else details.previousId) ?: return
            // Known already: the grid was sorted anew. Going on would repeat images.
            if (next in mState.value.ids) return
            mState.upd { copy(ids = if (isForward) ids.toMutableList().apply { add(next) } else listOf(next) + ids) }
        }
    }

    private fun keep(result: ImageDetailsResult) {
        if (result !is ImageDetailsResult.Loaded) return
        val details = result.details
        mState.upd { copy(details = this.details + (details.image.id to details)) }
    }

    /** The answer to a change knows neither the grid nor the neighbours. */
    private fun keepTexts(saved: ImageDetails) = mState.upd {
        val known = details[saved.image.id] ?: return@upd this
        copy(details = details + (saved.image.id to known.copy(image = saved.image, description = saved.description)))
    }

    private fun keepMembership(imageId: String, collection: NamedCollection, isIn: Boolean) = mState.upd {
        val known = details[imageId] ?: return@upd this
        val collections = if (isIn) known.collections + (collection.id to collection.name) else known.collections - collection.id
        copy(details = details + (imageId to known.copy(collections = collections)))
    }

    private fun shownIds() = mState.value.shownIds(interactor.changes.value.gone)

    private fun State.shownIds(gone: Set<String>) = ids.filter { it == currentId || it !in gone }

    override fun onShown(id: String) {
        if (id != mState.value.currentId) show(id)
    }

    private fun show(id: String) {
        savedState[CURRENT] = id
        // What the user asked for was about the other image.
        sharing?.cancel()
        choosing.onImageShown(id)
        moving.close()
        asking.onDismissed()
        mState.upd {
            copy(
                currentId = id,
                failure = null,
                isDetailWanted = false,
                file = null,
                saveFormat = null,
                isKeeping = false,
                hasKeepFailed = false,
                isPreparingShare = false,
                toShare = null,
            )
        }
    }

    override fun onDetailWanted(id: String) {
        if (id == mState.value.currentId) mState.upd { copy(isDetailWanted = true) }
    }

    override fun onImageTapped() = mState.upd { copy(areBarsShown = !areBarsShown) }

    override fun onDetailsOpened() = showDetails(true)

    override fun onDetailsClosed() {
        showDetails(false)
        editing.onLeaving()
    }

    override fun onTextChanged(field: TextField, text: String) {
        val id = mState.value.currentId
        // Never from what the grid or the phone knows: that may be older.
        val onServer = mState.value.details[id]?.texts ?: editing.state.value.draft?.base ?: return
        editing.onChanged(id, onServer, field, text)
    }

    override fun onTextLeft() = editing.onFieldLeft()

    override fun onTextsRetry() {
        interactor.findServer()
        editing.save()
    }

    override fun onConflictSolved(field: TextField, keepMine: Boolean) = editing.onConflictSolved(field, keepMine)

    override fun onRestoreAndSave() = editing.onRestoreAndSave()

    override fun onKeepEditing() {
        editing.onKeepEditing()
        showDetails(true)
    }

    override fun onTextsDiscarded() = editing.onDiscarded()

    private fun isIn(collectionId: String) = mState.value.run { collectionId in details[currentId]?.collections.orEmpty() }

    override fun onRemovedFrom(collectionId: String) {
        val name = mState.value.run { details[currentId]?.collections?.get(collectionId) } ?: return
        choosing.onRemoved(NamedCollection(collectionId, name))
    }

    override fun onMoveToSection() {
        grid?.collectionId?.let(::openSections)
    }

    override fun onSectionsOpened(collectionId: String) {
        // What the app says afterwards would lie below the details.
        onDetailsClosed()
        openSections(collectionId)
    }

    private fun openSections(collectionId: String) {
        val state = mState.value
        val details = state.details[state.currentId]?.takeIf { state.canEdit && state.knowsSections } ?: return
        val name = details.collections[collectionId] ?: return
        moving.open(NamedCollection(collectionId, name), images = 1, details.sections[collectionId]?.id)
    }

    private fun moveToSection(collection: NamedCollection, to: NamedSection?, from: String?) {
        val id = mState.value.currentId
        viewModelScope.launch {
            if (interactor.moveToSection(listOf(id), collection, to, from).isEmpty()) return@launch
            mState.upd {
                val known = details[id] ?: return@upd this
                val sections = if (to == null) known.sections - collection.id else known.sections + (collection.id to to)
                copy(details = details + (id to known.copy(sections = sections)))
            }
        }
    }

    override fun onRemovalUndone() = choosing.onUndo()
    override fun onRemovalNoticeSeen(number: Long) = choosing.onUndoTimeout(number)
    override fun onChooserOpened() = choosing.onOpened()
    override fun onChooserRetry() = choosing.onRetry()
    override fun onCollectionSearch(text: String) = choosing.onSearchChange(text)

    override fun onCollectionPicked(id: String?) {
        val collection = choosing.state.value.names?.find { it.id == id } ?: return
        choosing.onPicked(collection, isIn(collection.id))
    }

    override fun onNewCollection() = choosing.onNewCollection()
    override fun onNewCollectionNameChange(name: String) = choosing.onNameChange(name)
    override fun onNewCollectionNameDone() = choosing.onNameDone()
    override fun onNewCollectionDismissed() = choosing.onNameDismissed()
    override fun onChooserDone() = choosing.onDone()
    override fun onChooserDismissed() = choosing.onDismissed()
    override fun onChooserKept() = choosing.onKeepEditing()
    override fun onChooserDiscarded() = choosing.onDiscarded()

    private fun showDetails(areOpen: Boolean) {
        savedState[DETAILS] = areOpen
        mState.upd { copy(areDetailsOpen = areOpen) }
    }

    override fun onMoveToTrash() {
        val state = mState.value
        val id = state.currentId
        // A text that is still being saved or asked about comes first.
        if (!state.canEdit || state.trashing != null || editing.state.value.draft != null) return
        mState.upd { copy(trashing = id) }
        viewModelScope.launch {
            if (interactor.moveImagesToTrash(listOf(id), state.details[id]?.collections?.size ?: 0).isNotEmpty()) leave(id)
            mState.upd { copy(trashing = null) }
        }
    }

    override fun onMoveToTrashFromDetails() {
        if (!mState.value.canEdit) return
        val id = mState.value.currentId
        onDetailsClosed()
        viewModelScope.launch {
            val settled = editing.state.first { (draft) -> draft == null || !draft.isLeaving || (!draft.isSaving && draft.problem != null) }
            // Otherwise the question about the text is open, or the user went on editing.
            if (settled.draft == null && mState.value.currentId == id) onMoveToTrash()
        }
    }

    override fun onCompress() {
        val state = mState.value
        if (!state.canEdit || state.compressing != null || state.details[state.currentId]?.canCompress != true) return
        // What the app says afterwards would lie below the details.
        onDetailsClosed()
        asking.ask(listOf(state.currentId))
    }

    override fun onCompressRetry() {
        interactor.findServer()
        asking.onRetry()
    }

    override fun onCompressDismissed() = asking.onDismissed()

    override fun onCompressConfirmed() {
        if (!mState.value.canEdit) return
        val id = asking.onConfirmed()?.singleOrNull() ?: return
        mState.upd { copy(compressing = id) }
        viewModelScope.launch {
            interactor.compressImage(id)
            mState.upd { copy(compressing = null) }
        }
    }

    /** The files they had are not on the phone any more. The new one is loaded when its details are there. */
    private fun onCompressed(ids: Set<String>) = mState.upd {
        val outdated = details.filter { (id, known) -> id in ids && known.canCompress }
        copy(
            details = details + outdated.mapValues { (_, known) -> known.copy(canCompress = false, isCompressingSuggested = false) },
            file = if (currentId in outdated) null else file,
        )
    }

    override fun onKeepOriginal() {
        val state = mState.value
        val id = state.currentId
        if (!state.canEdit || state.isKeeping) return
        mState.upd { copy(isKeeping = true, hasKeepFailed = false) }
        viewModelScope.launch {
            val failure = interactor.keepOriginal(id)
            mState.upd {
                val known = this.details[id]
                val isKept = failure == null && known != null
                copy(
                    details = if (isKept) this.details + (id to known.copy(isCompressingSuggested = false)) else this.details,
                    isKeeping = isKeeping && id != currentId,
                    hasKeepFailed = if (id == currentId) failure != null else hasKeepFailed,
                )
            }
        }
    }

    private fun onEditNotice(notice: EditNotice?) {
        when (notice) {
            // Also when it turns out later that a lost request was carried out.
            is EditNotice.ImagesTrashed -> if (mState.value.currentId in notice.ids) leave(mState.value.currentId)
            is EditNotice.ImagesRestored -> notice.ids.firstOrNull { it in mState.value.ids }?.let { id ->
                show(id)
                mState.upd { copy(jumps = jumps + 1) }
            }
            // The section may have another name or be gone: the server says.
            is EditNotice.ImagesMovedBack -> if (mState.value.currentId in notice.ids) mState.upd { copy(attempt = attempt + 1) }
            else -> Unit
        }
    }

    /** The next image takes the place of this one, at the end the one before it. */
    private fun leave(id: String) {
        if (mState.value.currentId != id) return
        val ids = shownIds()
        val index = ids.indexOf(id)
        val next = ids.getOrNull(index + 1) ?: ids.getOrNull(index - 1)
        if (next == null) mState.upd { copy(isClosed = true) } else show(next)
    }

    override fun onShare() {
        if (mState.value.isPreparingShare) return
        mState.upd { copy(isPreparingShare = true) }
        sharing = viewModelScope.launch {
            // The file is described by the details: they come, or they fail.
            val state = mState.first { it.currentId in it.details || it.failure != null }
            val shared = state.toExport()?.let { interactor.share(it) }
            mState.upd { copy(isPreparingShare = false, toShare = shared) }
        }
    }

    override fun onShareOpened() = mState.upd { copy(toShare = null) }

    override fun onSaveOpened() {
        onDetailsClosed()
        mState.upd { copy(saveFormat = SaveFormat.STORED) }
    }

    override fun onSaveFormatChosen(format: SaveFormat) = mState.upd { copy(saveFormat = format) }

    override fun onSaveClosed() = mState.upd { copy(saveFormat = null) }

    override fun onSaveConfirmed() {
        val format = mState.value.saveChoice()?.selected ?: return
        mState.value.toExport()?.let { interactor.save(it, format) }
        onSaveClosed()
    }

    private fun State.toExport(): ExportImage? {
        val image = image(currentId) ?: return null
        val details = details[currentId]
        return ExportImage(currentId, downloadName(image.title, details?.fileName, image.savedAt), details?.file)
    }

    /** Without the details its format is not known, and the server that could convert it does not answer. */
    private fun State.saveChoice(): ItemSaveChoice? {
        val selected = saveFormat ?: return null
        val name = toExport()?.name ?: return null
        val format = details[currentId]?.file?.format
        val isStill = image(currentId)?.animatedFormat == null
        val formats = buildList {
            add(SaveFormat.STORED)
            if (isStill && format != null) {
                if (format != "jpeg") add(SaveFormat.JPEG)
                if (format != "png") add(SaveFormat.PNG)
            }
        }
        return ItemSaveChoice(name, formats, selected.takeIf { it in formats } ?: SaveFormat.STORED)
    }

    override fun onRetry() {
        interactor.findServer()
        mState.upd { copy(attempt = attempt + 1) }
    }

    private fun toUxState(
        state: State,
        changes: ChangedContent,
        edited: TextsState,
        choosing: ChoosingState,
        question: CompressQuestion?,
    ): ItemUxState {
        val gone = changes.gone
        // Texts that are not saved yet stay within reach.
        val isGone = state.currentId in gone && edited.draft == null && state.currentId != state.trashing
        val ids = state.shownIds(gone)
        return ItemUxState(
            pages = ids.map { id ->
                val image = state.image(id)
                ItemPage(
                    id = id,
                    smallUrl = interactor.smallUrl(id),
                    mediumUrl = interactor.mediumUrl(id),
                    title = image?.title,
                    width = image?.width ?: 0,
                    height = image?.height ?: 0,
                    file = state.file.takeIf { id == state.currentId },
                    isGone = id in gone && id != state.trashing,
                )
            },
            currentId = state.currentId,
            origin = origin(state),
            place = place(state, ids),
            areBarsShown = state.areBarsShown,
            contactTimes = state.contactTimes + state.attempt,
            about = if (isGone) null else state.about(),
            texts = if (isGone) null else state.texts(edited),
            collections = if (isGone) null else state.collections(choosing),
            chooser = if (isGone || !state.areDetailsOpen || !choosing.isOpen) null else state.chooser(choosing).takeIf { it.isReady },
            leaving = edited.draft?.toLeaving(),
            hint = state.hint(),
            canMoveToSection = !isGone && state.canMoveToSection(),
            saveChoice = if (isGone) null else state.saveChoice(),
            isPreparingShare = state.isPreparingShare,
            isMovingToTrash = state.trashing == state.currentId,
            canChange = state.canEdit,
            // One question at a time: what happens to the texts comes first.
            compressing = if (isGone) ItemCompressing() else state.compressing(question.takeIf { edited.draft?.isLeaving != true }),
            jumps = state.jumps,
            isClosed = state.isClosed,
            toShare = state.toShare,
            areDetailsOpen = state.areDetailsOpen && !isGone,
        )
    }

    /** Not once it was taken out of that collection. */
    private fun State.canMoveToSection(): Boolean {
        val collectionId = grid?.collectionId ?: return false
        return hasSections && knowsSections && details[currentId]?.collections.orEmpty().containsKey(collectionId)
    }

    private fun State.hint(): ItemHint? = when {
        failure == ListFailure.NotAllowed -> ItemHint.NotAllowed
        failure != null -> ItemHint.NoConnection
        // The details are known, but everything that changes them is grey.
        contactTimes > 0 && !canEdit -> ItemHint.NoConnection
        currentId !in details -> ItemHint.Loading
        else -> null
    }

    private fun State.compressing(question: CompressQuestion?): ItemCompressing {
        val details = details[currentId]
        return ItemCompressing(
            canCompress = details?.canCompress == true,
            isSuggested = details?.isCompressingSuggested == true,
            isRunning = compressing == currentId,
            isKeeping = isKeeping,
            hasKeepFailed = hasKeepFailed,
            question = question,
        )
    }

    private fun State.texts(edited: TextsState): ItemTexts? {
        val draft = edited.draft?.takeIf { it.id == currentId }
        val shown = draft?.mine ?: details[currentId]?.texts ?: return null
        fun text(field: TextField) = ItemText(
            text = shown[field],
            isTooLong = field.isTooLong(shown[field]),
            isSaved = field in edited.justSaved,
            theirs = draft?.takeIf { field in it.conflicts }?.theirs?.get(field),
        )
        return ItemTexts(
            title = text(TextField.TITLE),
            description = text(TextField.DESCRIPTION),
            isEnabled = canEdit || draft != null,
            isSaving = draft?.isSaving == true,
            problem = draft?.problem,
        )
    }

    private fun State.collections(choosing: ChoosingState): ItemCollections? {
        val known = details[currentId]?.collections ?: return null
        val sections = details[currentId]?.sections.orEmpty()
        val pending = choosing.pending.mapKeys { it.key.id }
        val coming = choosing.pending.filterValues {
            it
        }.keys.filter { it.id !in known }.map { CollectionChip(it.id, it.name, isBusy = true) }
        return ItemCollections(
            chips = known.map { (id, name) -> CollectionChip(id, name, isBusy = id in pending, sections[id]?.name) } + coming,
            isEnabled = canEdit,
            canMoveToSection = knowsSections,
            isOpening = choosing.isOpen && !chooser(choosing).isReady,
            problem = choosing.problem,
            removedFrom = choosing.takenOut?.let { RemovedFrom(it.number, it.collection.name) },
        )
    }

    private val ItemChooser.isReady get() = picker != null || hasFailed

    private fun State.chooser(choosing: ChoosingState): ItemChooser {
        val isIn = details[currentId]?.collections
        val pending = choosing.pending.mapKeys { it.key.id }
        val hasSearch = choosing.names.orEmpty().size > CollectionPicker.SEARCH_ABOVE
        val wanted = choosing.search.trim()
        return ItemChooser(
            picker = choosing.names?.takeIf { isIn != null }?.let { names ->
                CollectionPicker(
                    rows = names.filter { !hasSearch || it.name.contains(wanted, ignoreCase = true) }
                        .map {
                            CollectionRow(
                                it.id,
                                it.name,
                                pending[it.id] ?: (it.id in isIn.orEmpty()),
                                isBusy = it.id in pending,
                                isHidden = it.isHidden,
                            )
                        },
                    search = choosing.search.takeIf { hasSearch },
                    newCollection = choosing.newCollection,
                    canCreate = canEdit,
                )
            },
            hasFailed = choosing.hasNamesFailed,
            isEnabled = canEdit,
            problem = choosing.problem,
            isLeaving = choosing.isLeaving,
        )
    }

    private fun TextsDraft.toLeaving(): ItemLeaving? = when {
        !isLeaving -> null
        isSaving -> ItemLeaving.Saving
        else -> problem?.let(ItemLeaving::Question)
    }

    private fun State.about(): ItemAbout? {
        val image = image(currentId) ?: return null
        val details = details[currentId]
        return ItemAbout(
            savedAt = image.savedAt,
            width = image.width,
            height = image.height,
            title = image.title?.takeIf { it.isNotBlank() },
            description = details?.description,
            collections = details?.collections?.map { (id, name) ->
                listOfNotNull(name, details.sections[id]?.name).joinToString(SECTION_SEPARATOR)
            },
            format = details?.file?.format?.let { if (it == "webp") "WebP" else it.uppercase() },
            isCompressed = details?.isCompressed == true,
            compression = details?.compression,
            bytes = details?.file?.size,
            sourceUrl = details?.sourceUrl,
            screenshot = details?.screenshot,
        )
    }

    private fun State.image(id: String): ServerImage? = details[id]?.image ?: images[id]

    private fun origin(state: State): ItemOrigin = when (grid) {
        null -> ItemOrigin.Nowhere
        ImageGrid.Library -> ItemOrigin.Library
        ImageGrid.Unsorted -> ItemOrigin.Unsorted
        is ImageGrid.Collection, is ImageGrid.OutsideSections -> ItemOrigin.Collection(state.collectionName ?: state.nameOf(grid))
        is ImageGrid.Section -> ItemOrigin.Section(
            state.nameOf(grid),
            state.collectionName
                ?: state.details.values.firstNotNullOfOrNull { it.sections[grid.collectionId]?.takeIf { of -> of.id == grid.id } }?.name,
        )
    }

    private fun State.nameOf(grid: ImageGrid) = details.values.firstNotNullOfOrNull { it.collections[grid.collectionId] }

    /** What the server said about this image, or counted from the closest one it said something about: a swipe does not wait. */
    private fun place(state: State, ids: List<String>): GridPlace? {
        val index = ids.indexOf(state.currentId)
        val (closest, known) = ids.withIndex()
            .mapNotNull { (at, id) -> state.details[id]?.place?.let { at to it } }
            .minByOrNull { (at, _) -> abs(at - index) } ?: return null
        val number = known.number + index - closest
        return if (number in 1..known.count) known.copy(number = number) else null
    }

    private companion object {
        /** The image the user is on: Android may close the app. */
        const val CURRENT = "current"

        const val DETAILS = "details"
        const val HAS_SECTIONS = "has-sections"

        /** So many images are known in both directions before the user gets there. */
        const val AHEAD = 3
    }
}

/** The grid the user came from, as the route says. */
private fun SavedStateHandle.openedGrid(): ImageGrid? {
    val collectionId = get<String>(ItemRoutes.ARG_COLLECTION)
    return when (get<String>(ItemRoutes.ARG_IN)) {
        ItemRoutes.IN_LIBRARY -> ImageGrid.Library
        ItemRoutes.IN_UNSORTED -> ImageGrid.Unsorted
        ItemRoutes.IN_COLLECTION -> collectionId?.let(ImageGrid::Collection)
        ItemRoutes.IN_OUTSIDE_SECTIONS -> collectionId?.let(ImageGrid::OutsideSections)
        ItemRoutes.IN_SECTION -> get<String>(ItemRoutes.ARG_SECTION)?.let { ImageGrid.Section(collectionId ?: return null, it) }
        else -> null
    }
}
