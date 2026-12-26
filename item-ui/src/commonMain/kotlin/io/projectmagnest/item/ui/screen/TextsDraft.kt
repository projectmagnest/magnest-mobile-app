package io.projectmagnest.item.ui.screen

import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ImageEditor
import io.projectmagnest.content.ImageTexts
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.SaveTextsResult
import io.projectmagnest.content.TextField
import io.projectmagnest.content.texts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** Why the texts are not saved. */
enum class TextsProblem {
    TooLong,
    NoConnection,

    /** The answer was lost: it shows as soon as the server answers. */
    Unknown,
    NotAllowed,
    SignedOut,

    /** The same text was changed elsewhere. */
    Conflict,
    InTrash,
    Gone,
    Failed,
}

/**
 * Texts that are not saved yet.
 *
 * @param base what the server had when the user started.
 * @param conflicts texts that were changed elsewhere as well, to [theirs].
 * @param isLeaving the user closed the details: this must end before they can go on.
 */
internal data class TextsDraft(
    val id: String,
    val base: ImageTexts,
    val mine: ImageTexts,
    val isSaving: Boolean = false,
    val problem: TextsProblem? = null,
    val conflicts: Set<TextField> = emptySet(),
    val theirs: ImageTexts = ImageTexts(),
    val isLeaving: Boolean = false,
) {
    val isChanged: Boolean get() = mine.trimmed() != base
    val isTooLong: Boolean get() = TextField.entries.any { it.isTooLong(mine[it]) }
}

/** @param justSaved is confirmed for a moment. */
internal data class TextsState(val draft: TextsDraft? = null, val justSaved: Set<TextField> = emptySet())

/**
 * Editing the title and the description of one image (MOB-LIB-9). What was typed is only given up when the server has it or the user says
 * so; it also survives that Android closes the app.
 *
 * @param canEdit without it nothing is sent, and nothing is kept for later.
 * @param onSaved what the server has now.
 */
internal class TextsEditing(
    private val scope: CoroutineScope,
    private val savedState: SavedStateHandle,
    private val editor: ImageEditor,
    private val canEdit: () -> Boolean,
    private val onSaved: (ImageDetails) -> Unit,
) {
    private val mState = MutableStateFlow(TextsState(restored()))
    val state: StateFlow<TextsState> = mState.asStateFlow()

    private var confirmation: Job? = null

    /** The user left another field while a text was being saved. */
    private var isAnotherWaiting = false

    private fun restored(): TextsDraft? = savedState.get<ArrayList<String>>(DRAFT)?.takeIf {
        it.size == 5
    }?.let { (id, title, about, myTitle, myAbout) ->
        TextsDraft(id, ImageTexts(title, about), ImageTexts(myTitle, myAbout))
    }

    private fun set(draft: TextsDraft?) {
        mState.update { it.copy(draft = draft) }
        savedState[DRAFT] = draft?.let { arrayListOf(it.id, it.base.title, it.base.description, it.mine.title, it.mine.description) }
    }

    private fun change(apply: TextsDraft.() -> TextsDraft) = mState.value.draft?.let { set(it.apply()) }

    /** @param onServer what the image has, if the user starts now. */
    fun onChanged(id: String, onServer: ImageTexts, field: TextField, text: String) {
        val draft = mState.value.draft?.takeIf { it.id == id } ?: TextsDraft(id, onServer, onServer)
        val changed = draft.copy(mine = draft.mine.with(field, text), problem = draft.problem?.takeIf { it in Lasting })
        mState.update { it.copy(justSaved = it.justSaved - field) }
        set(changed.takeIf { it.mine != it.base || it.isSaving || it.problem != null })
    }

    /** The user left a field. */
    fun onFieldLeft() {
        val draft = mState.value.draft ?: return
        if (draft.isSaving) {
            isAnotherWaiting = true
        } else if (draft.problem !in Lasting) {
            save()
        }
    }

    /** "Try again". */
    fun save() {
        val draft = mState.value.draft ?: return
        if (draft.isSaving) return
        when {
            !draft.isChanged -> set(null)
            draft.isTooLong -> change { copy(problem = TextsProblem.TooLong) }
            !canEdit() -> change { copy(problem = TextsProblem.NoConnection) }
            else -> send(draft) { editor.saveTexts(draft.id, draft.base, draft.mine) }
        }
    }

    private fun send(sent: TextsDraft, request: suspend () -> SaveTextsResult) {
        change { copy(isSaving = true, problem = null) }
        scope.launch {
            when (val result = request()) {
                is SaveTextsResult.Saved -> onSaved(sent, result.details)
                is SaveTextsResult.Conflict -> fail(TextsProblem.Conflict) { copy(conflicts = result.fields, theirs = result.theirs) }
                SaveTextsResult.InTrash -> fail(TextsProblem.InTrash)
                SaveTextsResult.Gone -> fail(TextsProblem.Gone)
                is SaveTextsResult.Failed -> fail(result.toProblem())
            }
        }
    }

    private fun onSaved(sent: TextsDraft, details: ImageDetails) {
        val now = details.texts
        onSaved(details)
        change {
            // What was typed while it was being saved stays.
            val mine = TextField.entries.fold(mine) { texts, field ->
                if (mine[field] ==
                    sent.mine[field]
                ) {
                    texts.with(field, now[field])
                } else {
                    texts
                }
            }
            copy(base = now, mine = mine, isSaving = false)
        }
        confirm(TextField.entries.filter { sent.mine[it].trim() != sent.base[it] }.toSet())
        val rest = mState.value.draft ?: return
        val goesOn = isAnotherWaiting || rest.isLeaving
        isAnotherWaiting = false
        if (!rest.isChanged) {
            set(null)
        } else if (goesOn) {
            save()
        }
    }

    private fun fail(problem: TextsProblem, more: TextsDraft.() -> TextsDraft = { this }) {
        isAnotherWaiting = false
        change { copy(isSaving = false, problem = problem).more() }
    }

    private fun confirm(fields: Set<TextField>) {
        confirmation?.cancel()
        mState.update { it.copy(justSaved = fields) }
        confirmation = scope.launch {
            delay(CONFIRMATION)
            mState.update { it.copy(justSaved = emptySet()) }
        }
    }

    /** The server is reached again: if nobody knows whether the texts were saved, it does. */
    fun onServerReached() {
        val draft = mState.value.draft ?: return
        if (draft.problem == TextsProblem.Unknown && !draft.isSaving) send(draft) { editor.checkTexts(draft.id, draft.mine) }
        // Not sent by itself: an edit is never kept for later. But the user must see that it is still not saved.
        if (draft.problem == TextsProblem.NoConnection) change { copy(problem = TextsProblem.Failed) }
    }

    fun onConflictSolved(field: TextField, keepMine: Boolean) {
        val draft = mState.value.draft?.takeIf { field in it.conflicts } ?: return
        val theirs = draft.theirs[field]
        val rest = draft.conflicts - field
        set(
            draft.copy(
                base = draft.base.with(field, theirs),
                mine = if (keepMine) draft.mine else draft.mine.with(field, theirs),
                conflicts = rest,
                problem = TextsProblem.Conflict.takeIf { rest.isNotEmpty() },
            ),
        )
        if (rest.isEmpty()) save()
    }

    fun onRestoreAndSave() {
        val draft = mState.value.draft?.takeIf { !it.isSaving } ?: return
        if (!canEdit()) return change { copy(problem = TextsProblem.NoConnection) }.let { }
        send(draft) {
            val failure = editor.restore(listOf(draft.id))
            if (failure ==
                null
            ) {
                editor.saveTexts(draft.id, draft.base, draft.mine)
            } else {
                SaveTextsResult.Failed(failure.failure, failure.isKnown)
            }
        }
    }

    /** The user closed the details. If the texts cannot be saved now, a question follows. */
    fun onLeaving() {
        if (mState.value.draft == null) return
        change { copy(isLeaving = true) }
        onFieldLeft()
    }

    fun onKeepEditing() {
        change { copy(isLeaving = false) }
    }

    fun onDiscarded() = set(null)

    private fun SaveTextsResult.Failed.toProblem() = when {
        !isKnown -> TextsProblem.Unknown
        failure == ListFailure.NotAllowed -> TextsProblem.NotAllowed
        failure == ListFailure.SessionExpired -> TextsProblem.SignedOut
        !canEdit() -> TextsProblem.NoConnection
        else -> TextsProblem.Failed
    }

    private companion object {
        const val DRAFT = "texts-draft"
        val CONFIRMATION = 2.seconds

        /** Typing on does not solve these, and saving again by itself does not either. */
        val Lasting = setOf(TextsProblem.Conflict, TextsProblem.InTrash, TextsProblem.Gone, TextsProblem.NotAllowed)
    }
}
