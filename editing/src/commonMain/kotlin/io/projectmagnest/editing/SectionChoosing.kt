package io.projectmagnest.editing

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.SaveSectionResult
import io.projectmagnest.content.SectionEditor
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.content.sectionNameProblemOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * "Move to section" (CORE-SEC-5, 6), open.
 *
 * @param images how many are moved.
 * @param now the section they are in; `null` for none.
 * @param names every section of the collection; `null` until the server has said.
 * @param picked where they go; `null` for no section.
 * @param isLeaving the user wants to close it with a name in the field.
 */
data class SectionChooser(
    val collection: NamedCollection,
    val images: Int,
    val now: String?,
    val names: List<NamedSection>? = null,
    val hasFailed: Boolean = false,
    val picked: String? = now,
    val search: String = "",
    val newSection: NewCollectionField? = null,
    val isLeaving: Boolean = false,
    val canEdit: Boolean = true,
) {
    /** A name in the field is meant to become a section. */
    val canMove: Boolean get() = canEdit && names != null && (picked != now || !newSection?.name.isNullOrBlank())

    fun toPicker(): CollectionPicker? = names?.let { all ->
        val hasSearch = all.size > CollectionPicker.SEARCH_ABOVE
        val found = all.filter { !hasSearch || it.name.contains(search.trim(), ignoreCase = true) }
        CollectionPicker(
            rows = listOf(CollectionRow(null, null, picked == null, isNow = now == null)) +
                found.map { CollectionRow(it.id, it.name, it.id == picked, isNow = it.id == now) },
            search = search.takeIf { hasSearch },
            newCollection = newSection,
            canCreate = canEdit,
        )
    }
}

/** What the sheet "Move to section" reports. */
interface SectionChooserIntents {
    fun onSectionSearch(text: String)
    fun onSectionPicked(id: String?)
    fun onSectionsRetry()
    fun onNewSectionName()
    fun onNewSectionNameChange(name: String)
    fun onNewSectionNameDone()
    fun onNewSectionNameDismissed()
    fun onSectionChosen()
    fun onSectionChooserDismissed()
    fun onSectionChooserKept()
    fun onSectionChooserDiscarded()
}

/**
 * The one sheet to move images to a section, for a selection and for the item view. What was picked or typed survives the end of the process.
 *
 * @param sections all of a collection.
 * @param onMove the user's choice: the sheet is closed. `null` for no section.
 */
class SectionChoosing(
    private val scope: CoroutineScope,
    private val savedState: SavedStateHandle,
    private val editor: SectionEditor,
    private val sections: suspend (collectionId: String) -> SectionsResult,
    private val onMove: (collection: NamedCollection, to: NamedSection?, from: String?) -> Unit,
) : SectionChooserIntents {

    private val mState = MutableStateFlow(restored())
    val state: StateFlow<SectionChooser?> = mState.asStateFlow()

    private var loading: Job? = null

    init {
        if (mState.value != null) load()
    }

    private fun restored(): SectionChooser? = savedState.get<ArrayList<String>>(OPEN)?.takeIf { it.size == 7 }?.let { saved ->
        SectionChooser(
            NamedCollection(saved[0], saved[1]),
            images = saved[2].toInt(),
            now = saved[3].ifEmpty { null },
            picked = saved[4].ifEmpty { null },
            newSection = if (saved[5].isEmpty()) null else NewCollectionField(saved[6]),
        )
    }

    private fun set(chooser: SectionChooser?) {
        mState.value = chooser
        savedState[OPEN] = chooser?.run {
            val hasField = if (newSection == null) "" else "+"
            arrayListOf(
                collection.id,
                collection.name,
                "$images",
                now.orEmpty(),
                picked.orEmpty(),
                hasField,
                newSection?.name.orEmpty(),
            )
        }
    }

    private fun change(apply: SectionChooser.() -> SectionChooser) {
        mState.value?.let { set(it.apply()) }
    }

    /** @param now the section the images are in; `null` for none. */
    fun open(collection: NamedCollection, images: Int, now: String?) {
        set(SectionChooser(collection, images, now))
        load()
    }

    fun close() {
        loading?.cancel()
        set(null)
    }

    fun onCanEdit(canEdit: Boolean) {
        change { copy(canEdit = canEdit) }
        if (canEdit && mState.value?.hasFailed == true) load()
    }

    private fun load() {
        val id = mState.value?.collection?.id ?: return
        loading?.cancel()
        change { copy(hasFailed = false) }
        loading = scope.launch {
            val names = (sections(id) as? SectionsResult.Loaded)?.sections?.map { NamedSection(it.id, it.name) }
            change {
                copy(
                    names = names ?: this.names,
                    hasFailed = names == null && this.names == null,
                    // It was deleted meanwhile.
                    picked = if (names == null || picked == null || names.any { it.id == picked }) picked else now,
                )
            }
        }
    }

    override fun onSectionsRetry() = load()
    override fun onSectionSearch(text: String) = change { copy(search = text) }
    override fun onSectionPicked(id: String?) = change { copy(picked = id) }
    override fun onNewSectionName() = change { copy(newSection = NewCollectionField(search.trim()), search = "") }

    override fun onNewSectionNameChange(name: String) =
        change { if (newSection?.isCreating == false) copy(newSection = NewCollectionField(name)) else this }

    override fun onNewSectionNameDismissed() = change { if (newSection?.isCreating == false) copy(newSection = null) else this }
    override fun onNewSectionNameDone() = create(moves = false)

    override fun onSectionChosen() {
        val chooser = mState.value?.takeIf { it.canMove } ?: return
        if (chooser.newSection?.name.isNullOrBlank()) move() else create(moves = true)
    }

    private fun move() {
        val chooser = mState.value ?: return
        close()
        onMove(chooser.collection, chooser.names.orEmpty().find { it.id == chooser.picked }, chooser.now)
    }

    private fun create(moves: Boolean) {
        val chooser = mState.value ?: return
        val field = chooser.newSection?.takeIf { !it.isCreating } ?: return
        val problem =
            sectionNameProblemOf(field.name)?.let(NewCollectionProblem::Name) ?: NewCollectionProblem.NoAnswer.takeIf { !chooser.canEdit }
        if (problem != null) return change { copy(newSection = field.copy(problem = problem)) }
        val creating = field.copy(problem = null, isCreating = true)
        change { copy(newSection = creating) }
        scope.launch {
            val result = editor.createSection(chooser.collection.id, field.name)
            // Closed meanwhile, and perhaps opened again for other images.
            if (mState.value?.newSection !== creating) return@launch
            if (result !is SaveSectionResult.Saved) {
                return@launch change { copy(newSection = field.copy(problem = result.toNewCollectionProblem())) }
            }
            val new = NamedSection(result.section.id, result.section.name)
            change { copy(names = listOf(new) + names.orEmpty().filter { it.id != new.id }, picked = new.id, newSection = null) }
            if (moves) move()
        }
    }

    override fun onSectionChooserDismissed() {
        val field = mState.value?.newSection
        when {
            field?.isCreating == true -> Unit
            field == null || field.name.isBlank() -> close()
            else -> change { copy(isLeaving = true) }
        }
    }

    override fun onSectionChooserKept() = change { copy(isLeaving = false) }
    override fun onSectionChooserDiscarded() = close()

    private companion object {
        const val OPEN = "move-to-section"
    }
}
