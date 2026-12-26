package io.projectmagnest.editing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.projectmagnest.editing.resources.Res
import io.projectmagnest.editing.resources.editing_discard
import io.projectmagnest.editing.resources.editing_keep_editing
import io.projectmagnest.editing.resources.editing_keep_mine
import io.projectmagnest.editing.resources.editing_leave_title
import io.projectmagnest.editing.resources.editing_theirs
import io.projectmagnest.editing.resources.editing_theirs_empty
import io.projectmagnest.editing.resources.editing_use_other
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonRow
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestDialog
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.stringResource

/** Below a field whose text was changed elsewhere as well: both texts are there, so nothing is lost by mistake. */
@Composable
fun TextConflict(theirs: String, onKeepMine: () -> Unit, onUseTheirs: () -> Unit, modifier: Modifier = Modifier) = Column(
    modifier,
    verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall),
) {
    val typography = MagnestTheme.typography
    val colors = MagnestTheme.colors
    Text(stringResource(Res.string.editing_theirs), style = typography.labelMedium, color = colors.textSecondary)
    SelectionContainer {
        Text(theirs.ifEmpty { stringResource(Res.string.editing_theirs_empty) }, style = typography.bodyLarge, color = colors.onSurface)
    }
    MagnestButtonRow {
        val button = Modifier.weight(1f).fillMaxHeight()
        MagnestButton(stringResource(Res.string.editing_keep_mine), onKeepMine, button)
        MagnestButton(stringResource(Res.string.editing_use_other), onUseTheirs, button, MagnestButtonVariant.Secondary)
    }
}

/** Before typed text is given up. @param message why it is not saved. */
@Composable
fun DiscardDialog(message: String, onKeepEditing: () -> Unit, onDiscard: () -> Unit) = MagnestDialog(
    title = stringResource(Res.string.editing_leave_title),
    message = message,
    onDismissRequest = onKeepEditing,
    showClose = false,
) {
    MagnestButton(stringResource(Res.string.editing_keep_editing), onKeepEditing, Modifier.fillMaxWidth())
    MagnestButton(stringResource(Res.string.editing_discard), onDiscard, Modifier.fillMaxWidth(), MagnestButtonVariant.Negative)
}

@ReferenceWidthPreview
@Composable
private fun TextConflictPreview() = MagnestTheme { TextConflict("Old hut", {}, {}) }
