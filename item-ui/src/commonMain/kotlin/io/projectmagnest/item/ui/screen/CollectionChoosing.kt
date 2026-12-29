package io.projectmagnest.item.ui.screen

import io.projectmagnest.content.PlaceInCollection
import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.RemoveImagesResult
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.content.nameProblemOf
import io.projectmagnest.editing.NewCollectionField
import io.projectmagnest.editing.NewCollectionProblem
import io.projectmagnest.editing.toNewCollectionProblem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why an image was not put into a collection, or not taken out of it. */
enum class CollectionProblem {
    NoConnection,

    /** The answer was lost: the collections of the image are read again when the server answers. */
    Unknown,
    NotAllowed,
    SignedOut,

    /** The image or the collection was deleted meanwhile. */
    Gone,
    Failed,
}

/** @param number tells one removal from the next. */
internal data class TakenOut(val number: Long, val collection: NamedCollection)

/**
 * @param imageId the image all of this is about.
 * @param names every collection of the user; `null` until the server has said.
 * @param pending what is being saved: the image will be in the collection, or not.
 * @param places where the image was in collections it was taken out of: put back, it is there again.
 * @param isLeaving the user wants to close the list with a name in the field.
 */
internal data class ChoosingState(
    val imageId: String,
    val isOpen: Boolean = false,
    val names: List<NamedCollection>? = null,
    val hasNamesFailed: Boolean = false,
    val search: String = "",
    val pending: Map<NamedCollection, Boolean> = emptyMap(),
    val places: Map<String, PlaceInCollection?> = emptyMap(),
    val newCollection: NewCollectionField? = null,
    val problem: CollectionProblem? = null,
    val takenOut: TakenOut? = null,
    val isLeaving: Boolean = false,
)

/**
 * Puts one image into collections and takes it out (MOB-LIB-9). A tick shows at once what was asked for, and that it is being saved; if
 * that fails, it jumps back and [ChoosingState.problem] says why.
 *
 * @param onChanged the server confirmed that the image is in the collection now, or no longer.
 * @param onOutdated what is known of the image is not true any more.
 */
internal class CollectionChoosing(
    imageId: String,
    private val scope: CoroutineScope,
    private val savedState: SavedStateHandle,
    private val editor: CollectionEditor,
    private val canEdit: () -> Boolean,
    private val onChanged: (imageId: String, collection: NamedCollection, isIn: Boolean) -> Unit,
    private val onOutdated: () -> Unit,
) {
    private val mState = MutableStateFlow(
        ChoosingState(
            imageId,
            isOpen = savedState[OPEN] ?: false,
            newCollection = savedState.get<String>(NAME)?.let {
                NewCollectionField(it)
            },
        ),
    )
    val state: StateFlow<ChoosingState> = mState.asStateFlow()

    private var loading: Job? = null
    private var removals = 0L

    init {
        if (mState.value.isOpen) load()
    }

    private fun change(apply: ChoosingState.() -> ChoosingState) {
        mState.update(apply)
        savedState[OPEN] = mState.value.isOpen
        savedState[NAME] = mState.value.newCollection?.name
    }

    /** What began for one image must not be shown at another. */
    private fun changeOf(imageId: String, apply: ChoosingState.() -> ChoosingState) = change {
        if (this.imageId ==
            imageId
        ) {
            apply()
        } else {
            this
        }
    }

    fun onImageShown(imageId: String) {
        loading?.cancel()
        change { ChoosingState(imageId) }
    }

    fun onOpened() {
        if (!canEdit()) return
        change { copy(isOpen = true, search = "", problem = null) }
        load()
    }

    private fun load() {
        loading?.cancel()
        change { copy(hasNamesFailed = false) }
        loading = scope.launch {
            val names = editor.collectionNames()
            change { copy(names = names ?: this.names, hasNamesFailed = names == null && this.names == null) }
        }
    }

    fun onRetry() = load()

    fun onSearchChange(text: String) = change { copy(search = text) }

    /** @param isIn what the user sees now. */
    fun onPicked(collection: NamedCollection, isIn: Boolean) = set(collection, !isIn, offerUndo = false)

    /** From the details, where nothing shows the way back: so "Undo" is offered. */
    fun onRemoved(collection: NamedCollection) = set(collection, false, offerUndo = true)

    fun onUndo() {
        val removal = mState.value.takenOut ?: return
        set(removal.collection, true, offerUndo = false)
    }

    fun onUndoTimeout(number: Long) = change { if (takenOut?.number == number) copy(takenOut = null) else this }

    private fun set(collection: NamedCollection, isIn: Boolean, offerUndo: Boolean) {
        val before = mState.value
        if (before.pending.keys.any { it.id == collection.id }) return
        if (!canEdit()) return change { copy(problem = CollectionProblem.NoConnection) }
        val imageId = before.imageId
        change { copy(pending = pending + (collection to isIn), problem = null, takenOut = null) }
        scope.launch {
            val failure = if (isIn) {
                editor.addToCollection(collection.id, mapOf(imageId to before.places[collection.id]))
            } else {
                when (val result = editor.removeFromCollection(collection.id, listOf(imageId))) {
                    is RemoveImagesResult.Failed -> result.reason
                    is RemoveImagesResult.Removed -> {
                        changeOf(imageId) {
                            copy(
                                places = places + (collection.id to result.places[imageId]),
                                takenOut = if (offerUndo) TakenOut(++removals, collection) else null,
                            )
                        }
                        null
                    }
                }
            }
            // First the truth, then the wish goes: otherwise the tick would jump back for a moment.
            if (failure == null) onChanged(imageId, collection, isIn)
            changeOf(imageId) { copy(pending = pending - collection, problem = failure?.toProblem() ?: problem) }
            if (failure?.failure == ListFailure.Gone) {
                onOutdated()
                if (mState.value.isOpen) load()
            }
        }
    }

    fun onNewCollection() = change { copy(newCollection = NewCollectionField(search.trim()), search = "") }

    fun onNameChange(name: String) = change {
        if (newCollection?.isCreating ==
            false
        ) {
            copy(newCollection = NewCollectionField(name))
        } else {
            this
        }
    }

    fun onNameDismissed() = change { if (newCollection?.isCreating == false) copy(newCollection = null) else this }

    /** The keyboard's button. */
    fun onNameDone() = create(closes = false)

    /** "Done": a name in the field is meant to become a collection. */
    fun onDone() {
        val field = mState.value.newCollection
        if (field == null || field.name.isBlank()) close() else create(closes = true)
    }

    /** Back, or a tap beside the list. */
    fun onDismissed() {
        val field = mState.value.newCollection
        when {
            field?.isCreating == true -> Unit
            field == null || field.name.isBlank() -> close()
            else -> change { copy(isLeaving = true) }
        }
    }

    fun onKeepEditing() = change { copy(isLeaving = false) }

    fun onDiscarded() = close()

    private fun close() = change { copy(isOpen = false, newCollection = null, search = "", isLeaving = false) }

    private fun create(closes: Boolean) {
        val state = mState.value
        val field = state.newCollection?.takeIf { !it.isCreating } ?: return
        val problem = nameProblemOf(field.name)?.let(NewCollectionProblem::Name) ?: NewCollectionProblem.NoAnswer.takeIf { !canEdit() }
        if (problem != null) return change { copy(newCollection = field.copy(problem = problem)) }
        change { copy(newCollection = field.copy(problem = null, isCreating = true)) }
        scope.launch {
            val result = editor.createCollection(CollectionTexts(field.name))
            if (result !is SaveCollectionResult.Saved) {
                changeOf(state.imageId) { copy(newCollection = field.copy(problem = result.toNewCollectionProblem())) }
                return@launch
            }
            val new = NamedCollection(result.collection.id, result.collection.name)
            changeOf(state.imageId) { copy(names = listOf(new) + names.orEmpty().filter { it.id != new.id }, newCollection = null) }
            if (mState.value.imageId != state.imageId) return@launch
            set(new, isIn = true, offerUndo = false)
            if (closes) close()
        }
    }

    fun onServerReached() {
        val state = mState.value
        // The details of the image are read again anyway and show how it went.
        if (state.problem == CollectionProblem.NoConnection || state.problem == CollectionProblem.Unknown) change { copy(problem = null) }
        if (state.isOpen && state.hasNamesFailed) load()
    }

    private fun EditFailure.toProblem() = when {
        !isKnown -> CollectionProblem.Unknown
        failure == ListFailure.NotAllowed -> CollectionProblem.NotAllowed
        failure == ListFailure.SessionExpired -> CollectionProblem.SignedOut
        failure == ListFailure.Gone -> CollectionProblem.Gone
        !canEdit() -> CollectionProblem.NoConnection
        else -> CollectionProblem.Failed
    }

    private companion object {
        const val OPEN = "collections"
        const val NAME = "new-collection"
    }
}
