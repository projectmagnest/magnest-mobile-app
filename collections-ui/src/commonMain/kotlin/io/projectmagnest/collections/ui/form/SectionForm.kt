package io.projectmagnest.collections.ui.form

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.SaveSectionResult
import io.projectmagnest.content.Section
import io.projectmagnest.content.SectionEditor
import io.projectmagnest.content.sectionNameProblemOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The open form for the name of a section (CORE-SEC-4, 7).
 *
 * @param id `null` for a new one.
 * @param base the name on the server when the user started.
 * @param theirs with [FormProblem.Conflict]: the name it was given elsewhere.
 * @param isLeaving the user wants to close it although the name is not saved.
 */
data class SectionForm(
    val id: String?,
    val base: String,
    val name: String,
    val isSaving: Boolean = false,
    val nameProblem: NameProblem? = null,
    val problem: FormProblem? = null,
    val theirs: String = "",
    val isLeaving: Boolean = false,
) {
    val isChanged: Boolean get() = name.trim() != base
}

/** Like [CollectionFormEditing], with a name only. What was typed survives the end of the process. */
internal class SectionFormEditing(
    private val scope: CoroutineScope,
    private val savedState: SavedStateHandle,
    private val collectionId: String,
    private val editor: SectionEditor,
    private val canEdit: () -> Boolean,
    private val onSaved: (Section) -> Unit,
) : SectionFormIntents {
    private val mForm = MutableStateFlow(restored())
    val form: StateFlow<SectionForm?> = mForm.asStateFlow()

    private fun restored(): SectionForm? = savedState.get<ArrayList<String>>(FORM)?.takeIf { it.size == 3 }?.let { (id, base, name) ->
        SectionForm(id.ifEmpty { null }, base, name)
    }

    private fun set(form: SectionForm?) {
        mForm.value = form
        savedState[FORM] = form?.run { arrayListOf(id.orEmpty(), base, name) }
    }

    private fun change(apply: SectionForm.() -> SectionForm) {
        mForm.value?.let { set(it.apply()) }
    }

    /** @param section `null` for a new one. */
    fun open(section: NamedSection? = null) {
        if (mForm.value == null) set(SectionForm(section?.id, section?.name.orEmpty(), section?.name.orEmpty()))
    }

    override fun onSectionNameChanged(name: String) = change {
        // Typing on does not solve a conflict, a missing permission or a section that is gone.
        if (isSaving) this else copy(name = name, nameProblem = null, problem = problem.takeIf { it in Lasting })
    }

    override fun onSectionSaved() {
        val form = mForm.value?.takeIf { !it.isSaving && it.problem != FormProblem.Conflict } ?: return
        val nameProblem = sectionNameProblemOf(form.name)
        when {
            form.id != null && !form.isChanged -> set(null)
            nameProblem != null -> change { copy(nameProblem = nameProblem) }
            !canEdit() -> change { copy(problem = FormProblem.NoConnection) }
            form.id == null -> send { editor.createSection(collectionId, form.name) }
            else -> send { editor.renameSection(collectionId, form.id, form.base, form.name) }
        }
    }

    private fun send(request: suspend () -> SaveSectionResult) {
        change { copy(isSaving = true, nameProblem = null, problem = null, isLeaving = false) }
        scope.launch {
            when (val result = request()) {
                is SaveSectionResult.Saved -> {
                    set(null)
                    onSaved(result.section)
                }
                is SaveSectionResult.BadName -> change { copy(isSaving = false, nameProblem = result.problem) }
                is SaveSectionResult.Conflict -> change { copy(isSaving = false, problem = FormProblem.Conflict, theirs = result.theirs) }
                SaveSectionResult.Gone -> change { copy(isSaving = false, problem = FormProblem.Gone) }
                is SaveSectionResult.Failed -> change { copy(isSaving = false, problem = result.reason.toProblem(canEdit())) }
            }
        }
    }

    override fun onSectionConflictSolved(keepMine: Boolean) {
        val form = mForm.value?.takeIf { it.problem == FormProblem.Conflict } ?: return
        if (!keepMine) return set(null)
        set(form.copy(base = form.theirs, problem = null))
        onSectionSaved()
    }

    /** See [CollectionFormEditing.onServerReached]. */
    fun onServerReached() {
        val form = mForm.value?.takeIf { !it.isSaving } ?: return
        when (form.problem) {
            FormProblem.Unknown -> send { editor.checkSection(collectionId, form.id, form.name) }
            FormProblem.NoConnection -> change { copy(problem = null) }
            else -> Unit
        }
    }

    override fun onSectionFormClosed() {
        val form = mForm.value ?: return
        if (form.isSaving) return
        if (form.isChanged) change { copy(isLeaving = true) } else set(null)
    }

    override fun onSectionFormKept() = change { copy(isLeaving = false) }

    override fun onSectionFormDiscarded() = set(null)

    private companion object {
        const val FORM = "section-form"
        val Lasting = setOf(FormProblem.Conflict, FormProblem.Gone, FormProblem.NotAllowed)
    }
}

/** What the form for a section reports. */
interface SectionFormIntents {
    fun onSectionNameChanged(name: String)
    fun onSectionSaved()
    fun onSectionConflictSolved(keepMine: Boolean)
    fun onSectionFormClosed()
    fun onSectionFormKept()
    fun onSectionFormDiscarded()
}
