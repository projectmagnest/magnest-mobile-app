package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

private val GlyphSize = 56.dp

/**
 * The design system's modal dialog: optional glyph, title, message and a column of full-width [actions], with an
 * optional close button.
 *
 * **Stateless and state-driven**: shown while the screen's state says so
 * (`if (uiState.dialog != null) MagnestDialog(…)`), so it survives rotation and is visible to tests.
 * [onDismissRequest] is the single "the user backed out" signal — system back, a tap outside and the close
 * button all call it, so a caller cannot handle only some of them.
 *
 * ```
 * MagnestDialog(title = …, message = …, onDismissRequest = viewModel::onDialogDismissed) {
 *     MagnestButton(cancel, viewModel::onDialogDismissed, Modifier.fillMaxWidth(), variant = Secondary)
 *     MagnestButton(delete, viewModel::onDeleteConfirmed, Modifier.fillMaxWidth(), variant = Negative)
 * }
 * ```
 */
@Composable
fun MagnestDialog(
    title: String,
    message: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = MagnestTheme.colors.primary,
    showClose: Boolean = true,
    closeContentDescription: String? = null,
    actions: @Composable ColumnScope.() -> Unit,
) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors

    Dialog(
        onDismissRequest = onDismissRequest,
        // The surface is sized from the screen gutters; the platform default width is tuned for large phones.
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(modifier = modifier.fillMaxWidth().padding(horizontal = dimens.screenEdge)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(dimens.radiusLarge))
                    .background(colors.surface)
                    .padding(horizontal = dimens.spaceRegular, vertical = dimens.spaceLarge),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
            ) {
                if (icon != null) {
                    Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(GlyphSize))
                }
                Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
                    Text(
                        text = title,
                        style = MagnestTheme.typography.titleLarge,
                        color = colors.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = message,
                        style = MagnestTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
                    content = actions,
                )
            }

            if (showClose) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(dimens.spaceSmall)
                        .size(dimens.touchTarget)
                        .clip(CircleShape)
                        .clickable(onClick = onDismissRequest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MagnestIcons.Close,
                        contentDescription = closeContentDescription,
                        tint = colors.onSurface,
                        modifier = Modifier.size(dimens.iconSize),
                    )
                }
            }
        }
    }
}

@ReferenceWidthPreview
@Composable
private fun DialogPreview() = MagnestTheme {
    MagnestDialog(
        title = "Discard changes?",
        message = "Your edits will be lost.",
        icon = MagnestIcons.AlertTriangle,
        iconTint = MagnestTheme.colors.warning,
        onDismissRequest = {},
    ) {
        MagnestButton("Keep editing", onClick = {}, modifier = Modifier.fillMaxWidth())
        MagnestButton(
            "Discard",
            onClick = {},
            variant = MagnestButtonVariant.Negative,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
