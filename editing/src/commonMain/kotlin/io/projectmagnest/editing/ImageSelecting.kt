package io.projectmagnest.editing

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.content.nameProblemOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SelectionWork { Add, TakeOut, Trash }

/** @param done images so far. Worth showing only when there is more than one group. */
data class SelectionProgress(val work: SelectionWork, val done: Int, val total: Int)

/**
 * Collections to put the selected images into. They are ticked first and all saved together.
 *
 * @param names every collection of the user; `null` until the server has said.
 * @param isLeaving the user wants to close it with a name in the field.
 */
data class SelectionChooser(
    val names: List<NamedCollection>? = null,
    val hasFailed: Boolean = false,
    val picked: Set<String> = emptySet(),
    val search: String = "",
    val newCollection: NewCollectionField? = null,
    val isLeaving: Boolean = false,
) {
    fun toPicker(): CollectionPicker? = names?.let { all ->
        val hasSearch = all.size > CollectionPicker.SEARCH_ABOVE
        CollectionPicker(
            rows = all.filter { !hasSearch || it.name.contains(search.trim(), ignoreCase = true) }
                .map { CollectionRow(it.id, it.name, it.id in picked) },
            search = search.takeIf { hasSearch },
            newCollection = newCollection,
        )
    }
}

/**
 * @param isActive a tap selects. It can be active with nothing selected yet.
 * @param progress `null`: nothing is being changed.
 * @param chooser `null`: closed.
 */
data class SelectionState(
    val ids: Set<String> = emptySet(),
    val isActive: Boolean = false,
    val canEdit: Boolean = false,
    val progress: SelectionProgress? = null,
    val chooser: SelectionChooser? = null,
) {
    val canAct: Boolean get() = canEdit && ids.isNotEmpty() && progress == null
}

/** Selecting several images on a screen with a grid, and what can be done with them (MOB-LIB-4). */
interface SelectionContract {
    val state: StateFlow<SelectionState>

    /** "Select images" in a menu. */
    fun onStarted()
    fun onToggled(id: String)

    /** These are selected now, and nothing else. */
    fun onSelected(ids: Set<String>)

    /** The X, back, or the user left the screen. What is being changed goes on. */
    fun onEnded()
    fun onMoveToTrash()

    /** Only on the page of a collection. */
    fun onTakeOut()
    fun onChoose()
    fun onChooserRetry()
    fun onSearchChange(text: String)
    fun onPicked(id: String)
    fun onNewCollection()
    fun onNameChange(name: String)
    fun onNameDismissed()
    fun onNameDone()

    /** A name in the field is meant to become a collection too. */
    fun onChosen()
    fun onChooserDismissed()
    fun onChooserKept()
    fun onChooserDiscarded()
}

/**
 * The one way to select images, for every ViewModel with a grid. The screen's ViewModel tells it when the server is reached or not and what
 * changed elsewhere.
 *
 * @param openCollection the collection whose page this is, as far as it is known.
 */
class ImageSelecting(
    private val scope: CoroutineScope,
    private val savedState: SavedStateHandle,
    private val editor: CollectionEditor,
    private val actions: EditActions,
    private val openCollection: () -> NamedCollection? = { null },
) : SelectionContract {

    private val mState = MutableStateFlow(restored())
    override val state: StateFlow<SelectionState> = mState.asStateFlow()

    private var loading: Job? = null

    init {
        if (mState.value.chooser != null) load()
    }

    private fun restored(): SelectionState {
        val ids = savedState.get<Array<String>>(IDS) ?: return SelectionState()
        val picked = savedState.get<Array<String>>(PICKED)
        val chooser = picked?.let { ids ->
            SelectionChooser(picked = ids.toSet(), newCollection = savedState.get<String>(NAME)?.let { NewCollectionField(it) })
        }
        return SelectionState(ids.toSet(), isActive = true, chooser = chooser)
    }

    private fun change(apply: SelectionState.() -> SelectionState) {
        mState.update(apply)
        val now = mState.value
        // Android has little room for this: a larger selection comes back smaller, and says so by its number.
        savedState[IDS] = if (now.isActive) now.ids.take(MAX_SAVED).toTypedArray() else null
        savedState[PICKED] = now.chooser?.picked?.toTypedArray()
        savedState[NAME] = now.chooser?.newCollection?.name
    }

    private fun changeChooser(apply: SelectionChooser.() -> SelectionChooser) = change { copy(chooser = chooser?.apply()) }

    fun onCanEdit(canEdit: Boolean) {
        change { copy(canEdit = canEdit) }
        if (canEdit && mState.value.chooser?.hasFailed == true) load()
    }

    /** What is no longer in the grid is no longer selected. */
    fun onContentChanged(changes: ChangedContent, grid: ImageGrid) {
        val ids = mState.value.ids
        val left = ids - changes.gone - changes.left[grid].orEmpty()
        if (left.size == ids.size) return
        if (left.isEmpty() && mState.value.progress == null) onEnded() else change { copy(ids = left) }
    }

    override fun onStarted() = change { copy(isActive = true) }

    override fun onToggled(id: String) = change {
        if (progress != null) this else copy(ids = if (id in ids) ids - id else ids + id, isActive = true)
    }

    override fun onSelected(ids: Set<String>) = change { if (progress != null) this else copy(ids = ids, isActive = true) }

    override fun onEnded() {
        loading?.cancel()
        change { SelectionState(canEdit = canEdit) }
    }

    override fun onMoveToTrash() = work(SelectionWork.Trash) { ids, onProgress -> actions.moveImagesToTrash(ids, onProgress = onProgress) }

    override fun onTakeOut() {
        val collection = openCollection() ?: return
        work(SelectionWork.TakeOut) { ids, onProgress -> actions.takeOutImages(ids, collection, onProgress) }
    }

    private fun work(work: SelectionWork, act: suspend (ids: List<String>, onProgress: (Int) -> Unit) -> Set<String>) {
        if (!mState.value.canAct) return
        val ids = mState.value.ids.toList()
        // Another object for every piece of work: a selection that was begun meanwhile is not touched by an old one.
        var mine = SelectionProgress(work, 0, ids.size)
        change { copy(progress = mine, chooser = null) }
        scope.launch {
            val done = act(ids) { count ->
                val next = mine.copy(done = count)
                // Not from the main thread, and nothing of it is saved.
                mState.update { if (it.progress === mine) it.copy(progress = next) else it }
                mine = next
            }
            change {
                val rest = this.ids - done
                when {
                    progress !== mine -> this
                    done.isNotEmpty() && rest.isEmpty() -> SelectionState(canEdit = canEdit)
                    else -> copy(ids = rest, progress = null)
                }
            }
        }
    }

    override fun onChoose() {
        if (!mState.value.canAct) return
        change { copy(chooser = SelectionChooser()) }
        load()
    }

    private fun load() {
        loading?.cancel()
        changeChooser { copy(hasFailed = false) }
        loading = scope.launch {
            val names = editor.collectionNames()
            changeChooser {
                copy(
                    names = names ?: this.names,
                    hasFailed = names == null && this.names == null,
                    picked = if (names == null) picked else picked.intersect(names.mapTo(HashSet()) { it.id }),
                )
            }
        }
    }

    override fun onChooserRetry() = load()
    override fun onSearchChange(text: String) = changeChooser { copy(search = text) }
    override fun onPicked(id: String) = changeChooser { copy(picked = if (id in picked) picked - id else picked + id) }
    override fun onNewCollection() = changeChooser { copy(newCollection = NewCollectionField(search.trim()), search = "") }

    override fun onNameChange(name: String) =
        changeChooser { if (newCollection?.isCreating == false) copy(newCollection = NewCollectionField(name)) else this }

    override fun onNameDismissed() = changeChooser { if (newCollection?.isCreating == false) copy(newCollection = null) else this }
    override fun onNameDone() = create(adds = false)

    override fun onChosen() {
        val field = mState.value.chooser?.newCollection
        if (field == null || field.name.isBlank()) add() else create(adds = true)
    }

    private fun add() {
        val chooser = mState.value.chooser ?: return
        val collections = chooser.names.orEmpty().filter { it.id in chooser.picked }
        if (collections.isEmpty()) return
        work(SelectionWork.Add) { ids, onProgress -> actions.addImages(ids, collections, onProgress) }
    }

    private fun create(adds: Boolean) {
        val state = mState.value
        val field = state.chooser?.newCollection?.takeIf { !it.isCreating } ?: return
        val problem = nameProblemOf(field.name)?.let(NewCollectionProblem::Name) ?: NewCollectionProblem.NoAnswer.takeIf { !state.canEdit }
        if (problem != null) return changeChooser { copy(newCollection = field.copy(problem = problem)) }
        val creating = field.copy(problem = null, isCreating = true)
        changeChooser { copy(newCollection = creating) }
        scope.launch {
            val result = editor.createCollection(CollectionTexts(field.name))
            // Closed meanwhile, and perhaps opened again for other images.
            if (mState.value.chooser?.newCollection !== creating) return@launch
            if (result !is SaveCollectionResult.Saved) {
                return@launch changeChooser { copy(newCollection = field.copy(problem = result.toNewCollectionProblem())) }
            }
            val new = NamedCollection(result.collection.id, result.collection.name)
            changeChooser {
                copy(names = listOf(new) + names.orEmpty().filter { it.id != new.id }, picked = picked + new.id, newCollection = null)
            }
            if (adds) add()
        }
    }

    override fun onChooserDismissed() {
        val field = mState.value.chooser?.newCollection
        when {
            field?.isCreating == true -> Unit
            field == null || field.name.isBlank() -> onChooserDiscarded()
            else -> changeChooser { copy(isLeaving = true) }
        }
    }

    override fun onChooserKept() = changeChooser { copy(isLeaving = false) }

    override fun onChooserDiscarded() {
        loading?.cancel()
        change { copy(chooser = null) }
    }

    private companion object {
        const val IDS = "selected"
        const val PICKED = "selected-collections"
        const val NAME = "selected-new-collection"
        const val MAX_SAVED = 500
    }
}
