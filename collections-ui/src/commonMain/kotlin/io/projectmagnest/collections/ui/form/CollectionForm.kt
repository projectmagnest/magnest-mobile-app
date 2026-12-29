package io.projectmagnest.collections.ui.form

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionField
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.RestoreCollectionResult
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.content.nameProblemOf
import io.projectmagnest.content.texts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Why the collection is not saved, apart from its name. */
enum class FormProblem {
    NoConnection,

    /** The answer was lost: it shows as soon as the server answers. */
    Unknown,
    NotAllowed,
    SignedOut,

    /** The same text was changed elsewhere. */
    Conflict,

    /** In the trash or deleted. */
    Gone,

    /** It is not in the trash either. */
    Deleted,
    Failed,
}

/**
 * The open form for a new collection or for the texts of one (MOB-LIB-6).
 *
 * @param id `null` for a new one.
 * @param base what the server had when the user started.
 * @param conflicts texts that were changed elsewhere as well, to [theirs].
 * @param isLeaving the user wants to close it although not everything is saved.
 */
data class CollectionForm(
    val id: String?,
    val base: CollectionTexts,
    val mine: CollectionTexts,
    val isSaving: Boolean = false,
    val nameProblem: NameProblem? = null,
    val problem: FormProblem? = null,
    val conflicts: Set<CollectionField> = emptySet(),
    val theirs: CollectionTexts = CollectionTexts(),
    val isLeaving: Boolean = false,
) {
    val isChanged: Boolean get() = mine.trimmed() != base
    val isDescriptionTooLong: Boolean get() = CollectionField.DESCRIPTION.isTooLong(mine.description)
}

/**
 * Fills in a [CollectionForm] and saves it. What was typed is only given up when the server has it or the user says so; it also survives
 * that Android closes the app.
 */
internal class CollectionFormEditing(
    private val scope: CoroutineScope,
    private val savedState: SavedStateHandle,
    private val editor: CollectionEditor,
    private val canEdit: () -> Boolean,
    private val onSaved: (CollectionEntry.Collection) -> Unit = {},
) {
    private val mForm = MutableStateFlow(restored())
    val form: StateFlow<CollectionForm?> = mForm.asStateFlow()

    private fun restored(): CollectionForm? =
        savedState.get<ArrayList<String>>(FORM)?.takeIf { it.size == 5 }?.let { (id, name, about, myName, myAbout) ->
            CollectionForm(id.ifEmpty { null }, CollectionTexts(name, about), CollectionTexts(myName, myAbout))
        }

    private fun set(form: CollectionForm?) {
        mForm.value = form
        savedState[FORM] = form?.run { arrayListOf(id.orEmpty(), base.name, base.description, mine.name, mine.description) }
    }

    private fun change(apply: CollectionForm.() -> CollectionForm) = mForm.value?.let { set(it.apply()) }

    /** @param onServer what the collection [id] has now. */
    fun open(id: String? = null, onServer: CollectionTexts = CollectionTexts()) {
        if (mForm.value == null) set(CollectionForm(id, onServer, onServer))
    }

    fun onChanged(field: CollectionField, text: String) {
        change {
            if (isSaving) return@change this
            copy(
                mine = mine.with(field, text),
                nameProblem = nameProblem.takeIf { field != CollectionField.NAME },
                problem = problem.takeIf { it in Lasting },
            )
        }
    }

    fun save() {
        val form = mForm.value?.takeIf { !it.isSaving && it.conflicts.isEmpty() } ?: return
        val nameProblem = nameProblemOf(form.mine.name)
        when {
            form.id != null && !form.isChanged -> set(null)
            nameProblem != null -> change { copy(nameProblem = nameProblem) }
            // Marked at its field.
            form.isDescriptionTooLong -> Unit
            !canEdit() -> change { copy(problem = FormProblem.NoConnection) }
            else -> send {
                if (form.id ==
                    null
                ) {
                    editor.createCollection(form.mine)
                } else {
                    editor.saveCollection(form.id, form.base, form.mine)
                }
            }
        }
    }

    private fun send(request: suspend () -> SaveCollectionResult) {
        change { copy(isSaving = true, nameProblem = null, problem = null, isLeaving = false) }
        scope.launch {
            when (val result = request()) {
                is SaveCollectionResult.Saved -> {
                    set(null)
                    onSaved(result.collection)
                }
                is SaveCollectionResult.BadName -> change { copy(isSaving = false, nameProblem = result.problem) }
                is SaveCollectionResult.Conflict ->
                    change { copy(isSaving = false, problem = FormProblem.Conflict, conflicts = result.fields, theirs = result.theirs) }
                SaveCollectionResult.Gone -> fail(FormProblem.Gone)
                is SaveCollectionResult.Failed -> fail(result.reason.toProblem(canEdit()))
            }
        }
    }

    private fun fail(problem: FormProblem) = change { copy(isSaving = false, problem = problem) }

    fun onConflictSolved(field: CollectionField, keepMine: Boolean) {
        val form = mForm.value?.takeIf { field in it.conflicts } ?: return
        val theirs = form.theirs[field]
        val rest = form.conflicts - field
        set(
            form.copy(
                base = form.base.with(field, theirs),
                mine = if (keepMine) form.mine else form.mine.with(field, theirs),
                conflicts = rest,
                problem = FormProblem.Conflict.takeIf { rest.isNotEmpty() },
            ),
        )
        if (rest.isEmpty()) save()
    }

    fun onRestoreAndSave() {
        val form = mForm.value?.takeIf { !it.isSaving } ?: return
        val id = form.id ?: return
        if (!canEdit()) {
            change { copy(problem = FormProblem.NoConnection) }
            return
        }
        change { copy(isSaving = true, problem = null) }
        scope.launch {
            when (val result = editor.restoreCollection(id)) {
                is RestoreCollectionResult.Restored -> {
                    // It may have come back with a number behind its name. That is nobody's edit.
                    val now = result.collection.texts
                    val mine = CollectionField.entries.fold(now) { texts, field ->
                        if (form.mine[field] != form.base[field]) texts.with(field, form.mine[field]) else texts
                    }
                    change { copy(base = now, mine = mine, isSaving = false) }
                    save()
                }
                is RestoreCollectionResult.Failed ->
                    fail(if (result.reason.failure == ListFailure.Gone) FormProblem.Deleted else result.reason.toProblem(canEdit()))
            }
        }
    }

    /** The server is reached again: if nobody knows whether the collection was saved, it does. */
    fun onServerReached() {
        val form = mForm.value?.takeIf { !it.isSaving } ?: return
        when (form.problem) {
            FormProblem.Unknown -> send { editor.checkCollection(form.id, form.mine) }
            // Not sent by itself: an edit is never kept for later.
            FormProblem.NoConnection -> change { copy(problem = null) }
            else -> Unit
        }
    }

    /** Cancel, back, or a tap beside the form. */
    fun onClose() {
        val form = mForm.value ?: return
        if (form.isSaving) return
        if (form.isChanged) change { copy(isLeaving = true) } else set(null)
    }

    fun onKeepEditing() {
        change { copy(isLeaving = false) }
    }

    fun onDiscarded() = set(null)

    private companion object {
        const val FORM = "collection-form"

        /** Typing on does not solve these. */
        val Lasting = setOf(FormProblem.Conflict, FormProblem.Gone, FormProblem.Deleted, FormProblem.NotAllowed)
    }
}

internal fun EditFailure.toProblem(canEdit: Boolean) = when {
    !isKnown -> FormProblem.Unknown
    failure == ListFailure.NotAllowed -> FormProblem.NotAllowed
    failure == ListFailure.SessionExpired -> FormProblem.SignedOut
    !canEdit -> FormProblem.NoConnection
    else -> FormProblem.Failed
}

/** What the form reports, the same for both screens that have it. */
interface CollectionFormIntents {
    fun onFormChanged(field: CollectionField, text: String)
    fun onFormSaved()
    fun onFormConflictSolved(field: CollectionField, keepMine: Boolean)
    fun onFormRestoreAndSave()
    fun onFormClosed()
    fun onFormKept()
    fun onFormDiscarded()
}
