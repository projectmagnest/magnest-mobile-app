package io.projectmagnest.editing

import io.projectmagnest.content.CompressActions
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
import kotlinx.coroutines.launch

enum class SelectionWork { Add, Move, TakeOut, Trash, BringBack, Delete, Compress }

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
                .map { CollectionRow(it.id, it.name, it.id in picked, isHidden = it.isHidden) },
            search = search.takeIf { hasSearch },
            newCollection = newCollection,
        )
    }
}

/**
 * @param isActive a tap selects. It can be active with nothing selected yet.
 * @param progress `null`: nothing is being changed.
 * @param chooser `null`: closed.
 * @param question before compressing; `null`: closed.
 */
data class SelectionState(
    val ids: Set<String> = emptySet(),
    val isActive: Boolean = false,
    val canEdit: Boolean = false,
    val progress: SelectionProgress? = null,
    val chooser: SelectionChooser? = null,
    val question: CompressQuestion? = null,
) {
    val canAct: Boolean get() = canEdit && ids.isNotEmpty() && progress == null
}

/** What can be done with several selected images of the library (MOB-LIB-4). */
interface SelectionContract : SelectingContract {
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

    /** Asks first. */
    fun onCompress()
    fun onCompressRetry()
    fun onCompressConfirmed()
    fun onCompressDismissed()
}

/**
 * Selecting images of the library, for every ViewModel with such a grid. The screen's ViewModel tells it when the server is reached or not
 * and what changed elsewhere.
 *
 * @param openCollection the collection whose page this is, as far as it is known.
 */
class ImageSelecting(
    private val scope: CoroutineScope,
    private val savedState: SavedStateHandle,
    private val editor: CollectionEditor,
    private val actions: EditActions,
    private val compressing: CompressActions,
    private val openCollection: () -> NamedCollection? = { null },
) : Selecting(scope, savedState), SelectionContract {

    private var loading: Job? = null
    private val asking = CompressAsking(scope, compressing)

    init {
        if (state.value.isActive) {
            savedState.get<Array<String>>(PICKED)?.let { picked ->
                val name = savedState.get<String>(NAME)
                change { copy(chooser = SelectionChooser(picked = picked.toSet(), newCollection = name?.let { NewCollectionField(it) })) }
                load()
            }
        }
        // After reading: every change is saved over what there was.
        scope.launch { asking.question.collect { change { copy(question = it) } } }
    }

    override fun onChange(now: SelectionState) {
        savedState[PICKED] = now.chooser?.picked?.toTypedArray()
        savedState[NAME] = now.chooser?.newCollection?.name
    }

    private fun changeChooser(apply: SelectionChooser.() -> SelectionChooser) = change { copy(chooser = chooser?.apply()) }

    override fun onCanEdit(canEdit: Boolean) {
        super.onCanEdit(canEdit)
        if (canEdit && state.value.chooser?.hasFailed == true) load()
    }

    /** What is no longer in the grid is no longer selected. */
    fun onContentChanged(changes: ChangedContent, grid: ImageGrid) = drop(changes.missing(state.value.ids, grid))

    override fun onEnded() {
        loading?.cancel()
        asking.onDismissed()
        super.onEnded()
    }

    override fun onCompress() {
        if (state.value.canAct) asking.ask(state.value.ids.toList())
    }

    override fun onCompressRetry() = asking.onRetry()
    override fun onCompressDismissed() = asking.onDismissed()

    override fun onCompressConfirmed() {
        val originals = (state.value.question as? CompressQuestion.Ready)?.estimate?.toCompress ?: return
        if (!state.value.canAct || asking.onConfirmed() == null) return
        work(SelectionWork.Compress) { ids, onProgress -> compressing.compressImages(ids, originals, onProgress) }
    }

    override fun onMoveToTrash() = work(SelectionWork.Trash) { ids, onProgress -> actions.moveImagesToTrash(ids, onProgress = onProgress) }

    override fun onTakeOut() {
        val collection = openCollection() ?: return
        work(SelectionWork.TakeOut) { ids, onProgress -> actions.takeOutImages(ids, collection, onProgress) }
    }

    override fun onChoose() {
        if (!state.value.canAct) return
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
        val field = state.value.chooser?.newCollection
        if (field == null || field.name.isBlank()) add() else create(adds = true)
    }

    private fun add() {
        val chooser = state.value.chooser ?: return
        val collections = chooser.names.orEmpty().filter { it.id in chooser.picked }
        if (collections.isEmpty()) return
        work(SelectionWork.Add) { ids, onProgress -> actions.addImages(ids, collections, onProgress) }
    }

    private fun create(adds: Boolean) {
        val now = state.value
        val field = now.chooser?.newCollection?.takeIf { !it.isCreating } ?: return
        val problem = nameProblemOf(field.name)?.let(NewCollectionProblem::Name) ?: NewCollectionProblem.NoAnswer.takeIf { !now.canEdit }
        if (problem != null) return changeChooser { copy(newCollection = field.copy(problem = problem)) }
        val creating = field.copy(problem = null, isCreating = true)
        changeChooser { copy(newCollection = creating) }
        scope.launch {
            val result = editor.createCollection(CollectionTexts(field.name))
            // Closed meanwhile, and perhaps opened again for other images.
            if (state.value.chooser?.newCollection !== creating) return@launch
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
        val field = state.value.chooser?.newCollection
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
        const val PICKED = "selected-collections"
        const val NAME = "selected-new-collection"
    }
}
