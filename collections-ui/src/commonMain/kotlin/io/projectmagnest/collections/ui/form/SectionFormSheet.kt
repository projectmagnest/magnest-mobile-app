package io.projectmagnest.collections.ui.form

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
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
import io.projectmagnest.collectionsui.resources.collections_form_name
import io.projectmagnest.collectionsui.resources.collections_form_save
import io.projectmagnest.collectionsui.resources.collections_section_form_create
import io.projectmagnest.collectionsui.resources.collections_section_form_gone
import io.projectmagnest.collectionsui.resources.collections_section_form_leaving
import io.projectmagnest.collectionsui.resources.collections_section_form_new
import io.projectmagnest.collectionsui.resources.collections_section_form_rename
import io.projectmagnest.collectionsui.resources.collections_section_name_taken
import io.projectmagnest.content.NameProblem
import io.projectmagnest.editing.DiscardDialog
import io.projectmagnest.editing.TextConflict
import io.projectmagnest.editing.text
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
import org.jetbrains.compose.resources.stringResource

/** The name of a new section, or of one that is there. @param collection the name of its collection. */
@Composable
internal fun SectionFormSheet(form: SectionForm, collection: String, intents: SectionFormIntents) {
    MagnestBottomSheet(onDismissRequest = intents::onSectionFormClosed) { Fields(form, collection, intents) }
    if (form.isLeaving) {
        DiscardDialog(
            form.problem?.let { stringResource(it.sectionText) } ?: stringResource(Res.string.collections_section_form_leaving),
            onKeepEditing = intents::onSectionFormKept,
            onDiscard = intents::onSectionFormDiscarded,
        )
    }
}

private val FormProblem.sectionText get() = if (this == FormProblem.Gone) Res.string.collections_section_form_gone else text

@Composable
private fun ColumnScope.Fields(form: SectionForm, collection: String, intents: SectionFormIntents) {
    val dimens = MagnestTheme.dimens
    val focus = remember { FocusRequester() }
    // Back at the name when it was refused: saving took the focus away.
    LaunchedEffect(form.nameProblem) { focus.requestFocus() }
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(start = dimens.screenEdge, end = dimens.screenEdge, bottom = dimens.spaceLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
    ) {
        Text(
            text = if (form.id == null) {
                stringResource(Res.string.collections_section_form_new, collection)
            } else {
                stringResource(Res.string.collections_section_form_rename)
            },
            style = MagnestTheme.typography.titleLarge,
            color = MagnestTheme.colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        form.problem?.let {
            MagnestInlineBanner(InlineBannerData(stringResource(it.sectionText), MagnestIcons.AlertTriangle), asCard = true)
        }
        MagnestTextField(
            value = form.name,
            onValueChange = intents::onSectionNameChanged,
            label = stringResource(Res.string.collections_form_name),
            enabled = !form.isSaving,
            isError = form.nameProblem != null,
            errorText = form.nameProblem?.let {
                stringResource(if (it == NameProblem.TAKEN) Res.string.collections_section_name_taken else it.text)
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { intents.onSectionSaved() }),
            modifier = Modifier.focusRequester(focus),
        )
        if (form.problem == FormProblem.Conflict) {
            TextConflict(
                form.theirs,
                onKeepMine = { intents.onSectionConflictSolved(true) },
                onUseTheirs = { intents.onSectionConflictSolved(false) },
            )
        }
        MagnestButtonRow {
            val button = Modifier.weight(1f).fillMaxHeight()
            MagnestButton(
                stringResource(Res.string.collections_form_cancel),
                intents::onSectionFormClosed,
                button,
                MagnestButtonVariant.Quiet,
                enabled = !form.isSaving,
            )
            MagnestButton(
                stringResource(if (form.id == null) Res.string.collections_section_form_create else Res.string.collections_form_save),
                intents::onSectionSaved,
                button,
                enabled = form.problem != FormProblem.Conflict && form.problem != FormProblem.Gone,
                loading = form.isSaving,
            )
        }
    }
}

private object NoSectionIntents : SectionFormIntents {
    override fun onSectionNameChanged(name: String) = Unit
    override fun onSectionSaved() = Unit
    override fun onSectionConflictSolved(keepMine: Boolean) = Unit
    override fun onSectionFormClosed() = Unit
    override fun onSectionFormKept() = Unit
    override fun onSectionFormDiscarded() = Unit
}

@ReferenceDevicePreview
@Composable
private fun SectionFormPreview() = MagnestTheme {
    Column(Modifier.background(MagnestTheme.colors.surface).padding(top = MagnestTheme.dimens.screenEdge)) {
        Fields(SectionForm(null, "", "Close-ups", nameProblem = NameProblem.TAKEN), "Mountains", NoSectionIntents)
    }
}
