package io.projectmagnest.collections.ui.form

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.projectmagnest.collectionsui.resources.Res
import io.projectmagnest.collectionsui.resources.collections_form_cancel
import io.projectmagnest.collectionsui.resources.collections_form_conflict
import io.projectmagnest.collectionsui.resources.collections_form_deleted
import io.projectmagnest.collectionsui.resources.collections_form_description
import io.projectmagnest.collectionsui.resources.collections_form_description_too_long
import io.projectmagnest.collectionsui.resources.collections_form_edit
import io.projectmagnest.collectionsui.resources.collections_form_failed
import io.projectmagnest.collectionsui.resources.collections_form_gone
import io.projectmagnest.collectionsui.resources.collections_form_leaving
import io.projectmagnest.collectionsui.resources.collections_form_name
import io.projectmagnest.collectionsui.resources.collections_form_new
import io.projectmagnest.collectionsui.resources.collections_form_no_connection
import io.projectmagnest.collectionsui.resources.collections_form_not_allowed
import io.projectmagnest.collectionsui.resources.collections_form_restore
import io.projectmagnest.collectionsui.resources.collections_form_save
import io.projectmagnest.collectionsui.resources.collections_form_signed_out
import io.projectmagnest.collectionsui.resources.collections_form_unknown
import io.projectmagnest.content.CollectionField
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.NameProblem
import io.projectmagnest.editing.DiscardDialog
import io.projectmagnest.editing.TextConflict
import io.projectmagnest.editing.text
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerAction
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.compose.uikit.MagnestTextField
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Name and description of a new collection, or of one that is there. */
@Composable
internal fun CollectionFormSheet(form: CollectionForm, intents: CollectionFormIntents) {
    MagnestBottomSheet(onDismissRequest = intents::onFormClosed) { Fields(form, intents) }
    if (form.isLeaving) {
        DiscardDialog(
            stringResource(form.problem?.text ?: Res.string.collections_form_leaving),
            onKeepEditing = intents::onFormKept,
            onDiscard = intents::onFormDiscarded,
        )
    }
}

@Composable
private fun ColumnScope.Fields(form: CollectionForm, intents: CollectionFormIntents) {
    val dimens = MagnestTheme.dimens
    val focus = remember { FocusRequester() }
    // Back at the name as well when it was refused: saving took the focus away.
    LaunchedEffect(form.nameProblem) { if (form.id == null || form.nameProblem != null) focus.requestFocus() }
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(start = dimens.screenEdge, end = dimens.screenEdge, bottom = dimens.spaceLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
    ) {
        Text(
            text = stringResource(if (form.id == null) Res.string.collections_form_new else Res.string.collections_form_edit),
            style = MagnestTheme.typography.titleLarge,
            color = MagnestTheme.colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        form.problem?.let { Problem(it, intents) }
        MagnestTextField(
            value = form.mine.name,
            onValueChange = { intents.onFormChanged(CollectionField.NAME, it) },
            label = stringResource(Res.string.collections_form_name),
            enabled = !form.isSaving,
            isError = form.nameProblem != null,
            errorText = form.nameProblem?.let { stringResource(it.text) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            modifier = Modifier.focusRequester(focus),
        )
        Conflict(CollectionField.NAME, form, intents)
        MagnestTextField(
            value = form.mine.description,
            onValueChange = { intents.onFormChanged(CollectionField.DESCRIPTION, it) },
            label = stringResource(Res.string.collections_form_description),
            enabled = !form.isSaving,
            isError = form.isDescriptionTooLong,
            errorText = stringResource(Res.string.collections_form_description_too_long),
            singleLine = false,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Conflict(CollectionField.DESCRIPTION, form, intents)
        MagnestButtonRow {
            val button = Modifier.weight(1f).fillMaxHeight()
            MagnestButton(
                stringResource(Res.string.collections_form_cancel),
                intents::onFormClosed,
                button,
                MagnestButtonVariant.Quiet,
                enabled = !form.isSaving,
            )
            MagnestButton(
                stringResource(Res.string.collections_form_save),
                intents::onFormSaved,
                button,
                enabled = form.conflicts.isEmpty() && form.problem != FormProblem.Gone && form.problem != FormProblem.Deleted,
                loading = form.isSaving,
            )
        }
    }
}

@Composable
private fun Conflict(field: CollectionField, form: CollectionForm, intents: CollectionFormIntents) {
    if (field !in form.conflicts) return
    TextConflict(
        form.theirs[field],
        onKeepMine = { intents.onFormConflictSolved(field, true) },
        onUseTheirs = { intents.onFormConflictSolved(field, false) },
    )
}

@Composable
private fun Problem(problem: FormProblem, intents: CollectionFormIntents) {
    val restore = InlineBannerAction(stringResource(Res.string.collections_form_restore), intents::onFormRestoreAndSave)
    MagnestInlineBanner(
        InlineBannerData(
            stringResource(problem.text),
            MagnestIcons.AlertTriangle,
            primary = restore.takeIf { problem == FormProblem.Gone },
        ),
        asCard = true,
    )
}

internal val FormProblem.text: StringResource
    get() = when (this) {
        FormProblem.NoConnection -> Res.string.collections_form_no_connection
        FormProblem.Unknown -> Res.string.collections_form_unknown
        FormProblem.NotAllowed -> Res.string.collections_form_not_allowed
        FormProblem.SignedOut -> Res.string.collections_form_signed_out
        FormProblem.Conflict -> Res.string.collections_form_conflict
        FormProblem.Gone -> Res.string.collections_form_gone
        FormProblem.Deleted -> Res.string.collections_form_deleted
        FormProblem.Failed -> Res.string.collections_form_failed
    }

private object NoIntents : CollectionFormIntents {
    override fun onFormChanged(field: CollectionField, text: String) = Unit
    override fun onFormSaved() = Unit
    override fun onFormConflictSolved(field: CollectionField, keepMine: Boolean) = Unit
    override fun onFormRestoreAndSave() = Unit
    override fun onFormClosed() = Unit
    override fun onFormKept() = Unit
    override fun onFormDiscarded() = Unit
}

@ReferenceDevicePreview
@Composable
private fun CollectionFormPreview() = MagnestTheme {
    Column(Modifier.background(MagnestTheme.colors.surface).padding(top = MagnestTheme.dimens.screenEdge)) {
        val texts = CollectionTexts("Mountains", "Peaks, ridges and the light on them.")
        Fields(CollectionForm("a", texts, texts, nameProblem = NameProblem.TAKEN), NoIntents)
    }
}
