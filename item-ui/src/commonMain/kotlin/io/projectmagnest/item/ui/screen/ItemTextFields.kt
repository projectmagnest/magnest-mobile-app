package io.projectmagnest.item.ui.screen

import io.projectmagnest.itemui.resources.Res
import io.projectmagnest.itemui.resources.item_title_too_long
import io.projectmagnest.itemui.resources.item_title_hint
import io.projectmagnest.itemui.resources.item_title
import io.projectmagnest.itemui.resources.item_texts_use_other
import io.projectmagnest.itemui.resources.item_texts_unknown
import io.projectmagnest.itemui.resources.item_texts_too_long
import io.projectmagnest.itemui.resources.item_texts_theirs_empty
import io.projectmagnest.itemui.resources.item_texts_theirs
import io.projectmagnest.itemui.resources.item_texts_signed_out
import io.projectmagnest.itemui.resources.item_texts_saving
import io.projectmagnest.itemui.resources.item_texts_restore
import io.projectmagnest.itemui.resources.item_texts_not_allowed
import io.projectmagnest.itemui.resources.item_texts_no_connection
import io.projectmagnest.itemui.resources.item_texts_leave_title
import io.projectmagnest.itemui.resources.item_texts_keep_mine
import io.projectmagnest.itemui.resources.item_texts_keep_editing
import io.projectmagnest.itemui.resources.item_texts_in_trash
import io.projectmagnest.itemui.resources.item_texts_gone
import io.projectmagnest.itemui.resources.item_texts_failed
import io.projectmagnest.itemui.resources.item_texts_discard
import io.projectmagnest.itemui.resources.item_texts_conflict
import io.projectmagnest.itemui.resources.item_text_saved
import io.projectmagnest.itemui.resources.item_retry
import io.projectmagnest.itemui.resources.item_description_too_long
import io.projectmagnest.itemui.resources.item_description_hint
import io.projectmagnest.itemui.resources.item_description
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.projectmagnest.content.TextField
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerAction
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestDialog
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.compose.uikit.MagnestTextField
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal class TextActions(
    val onChanged: (TextField, String) -> Unit = { _, _ -> },
    val onLeft: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onConflictSolved: (field: TextField, keepMine: Boolean) -> Unit = { _, _ -> },
    val onRestoreAndSave: () -> Unit = {},
)

/** The title and the description, saved when the user goes on to something else (MOB-LIB-9). */
@Composable
internal fun ItemTextFields(texts: ItemTexts, actions: TextActions) = Column(
    verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceRegular),
) {
    texts.problem?.takeIf { it != TextsProblem.TooLong }?.let { Problem(it, actions) }
    Field(TextField.TITLE, texts.title, texts, actions)
    Field(TextField.DESCRIPTION, texts.description, texts, actions)
}

@Composable
private fun Field(field: TextField, text: ItemText, texts: ItemTexts, actions: TextActions) {
    val focus = LocalFocusManager.current
    var hadFocus by remember { mutableStateOf(false) }
    val isTitle = field == TextField.TITLE
    Column(verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall)) {
        MagnestTextField(
            value = text.text,
            onValueChange = { actions.onChanged(field, it) },
            label = stringResource(if (isTitle) Res.string.item_title else Res.string.item_description),
            placeholder = stringResource(if (isTitle) Res.string.item_title_hint else Res.string.item_description_hint),
            enabled = texts.isEnabled,
            isError = text.isTooLong,
            errorText = stringResource(if (isTitle) Res.string.item_title_too_long else Res.string.item_description_too_long),
            supportingText = if (text.isSaved) stringResource(Res.string.item_text_saved) else null,
            singleLine = isTitle,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = if (isTitle) ImeAction.Done else ImeAction.Default,
            ),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.onFocusChanged {
                if (hadFocus && !it.hasFocus) actions.onLeft()
                hadFocus = it.hasFocus
            },
        )
        if (text.theirs != null) Choice(field, text.theirs, actions)
    }
}

/** Both texts are there, so nothing is lost by mistake. */
@Composable
private fun Choice(field: TextField, theirs: String, actions: TextActions) {
    val typography = MagnestTheme.typography
    val colors = MagnestTheme.colors
    Text(stringResource(Res.string.item_texts_theirs), style = typography.labelMedium, color = colors.textSecondary)
    SelectionContainer {
        Text(theirs.ifEmpty { stringResource(Res.string.item_texts_theirs_empty) }, style = typography.bodyLarge, color = colors.onSurface)
    }
    MagnestButtonRow {
        val button = Modifier.weight(1f).fillMaxHeight()
        MagnestButton(stringResource(Res.string.item_texts_keep_mine), { actions.onConflictSolved(field, true) }, button)
        MagnestButton(
            stringResource(Res.string.item_texts_use_other),
            { actions.onConflictSolved(field, false) },
            button,
            MagnestButtonVariant.Secondary,
        )
    }
}

@Composable
private fun Problem(problem: TextsProblem, actions: TextActions) = MagnestInlineBanner(
    InlineBannerData(
        message = stringResource(problem.text),
        icon = MagnestIcons.AlertTriangle,
        style = InlineBannerStyle.Warning,
        primary = when (problem) {
            TextsProblem.NoConnection, TextsProblem.Failed, TextsProblem.SignedOut ->
                InlineBannerAction(stringResource(Res.string.item_retry), actions.onRetry)
            TextsProblem.InTrash -> InlineBannerAction(stringResource(Res.string.item_texts_restore), actions.onRestoreAndSave)
            else -> null
        },
    ),
    asCard = true,
)

private val TextsProblem.text: StringResource
    get() = when (this) {
        TextsProblem.TooLong -> Res.string.item_texts_too_long
        TextsProblem.NoConnection -> Res.string.item_texts_no_connection
        TextsProblem.Unknown -> Res.string.item_texts_unknown
        TextsProblem.NotAllowed -> Res.string.item_texts_not_allowed
        TextsProblem.SignedOut -> Res.string.item_texts_signed_out
        TextsProblem.Conflict -> Res.string.item_texts_conflict
        TextsProblem.InTrash -> Res.string.item_texts_in_trash
        TextsProblem.Gone -> Res.string.item_texts_gone
        TextsProblem.Failed -> Res.string.item_texts_failed
    }

/** The details are closed and the texts are not saved: until that is decided, nothing else can be done with the image. */
@Composable
internal fun ItemLeavingDialog(leaving: ItemLeaving, onKeepEditing: () -> Unit, onDiscard: () -> Unit) = when (leaving) {
    ItemLeaving.Saving -> MagnestDialog(
        title = stringResource(Res.string.item_texts_saving),
        message = "",
        onDismissRequest = {},
        showClose = false,
    ) { MagnestLoader(MagnestTheme.colors.primary, Modifier.align(Alignment.CenterHorizontally)) }
    is ItemLeaving.Question -> MagnestDialog(
        title = stringResource(Res.string.item_texts_leave_title),
        message = stringResource(leaving.problem.text),
        onDismissRequest = onKeepEditing,
        showClose = false,
    ) {
        MagnestButton(stringResource(Res.string.item_texts_keep_editing), onKeepEditing, Modifier.fillMaxWidth())
        MagnestButton(stringResource(Res.string.item_texts_discard), onDiscard, Modifier.fillMaxWidth(), MagnestButtonVariant.Negative)
    }
}

@ReferenceWidthPreview
@Composable
private fun ItemConflictPreview() = MagnestTheme {
    ItemTextFields(
        ItemTexts(ItemText("Hut", theirs = "Old hut"), ItemText(""), isEnabled = true, problem = TextsProblem.Conflict),
        TextActions(),
    )
}
