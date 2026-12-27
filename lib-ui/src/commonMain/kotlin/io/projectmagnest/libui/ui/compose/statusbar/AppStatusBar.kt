package io.projectmagnest.libui.ui.compose.statusbar

import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/**
 * The app bar the host draws once above the `NavHost`: optional back button, title (and subtitle), the
 * screen's actions, then — when the screen declared menu options — the shared menu button. Stateless; the
 * host feeds it from [AppStatusBarController] and [AppMenuController].
 *
 * It pads itself below the system status bar (the activity is edge-to-edge) and paints its surface behind it.
 *
 * @param isOverImage a screen that has the whole window draws it itself, over an image: see-through, and without a line below.
 */
@Composable
fun AppStatusBar(
    config: AppStatusBarConfig,
    modifier: Modifier = Modifier,
    onMenuClick: (() -> Unit)? = null,
    menuContentDescription: String? = null,
    backContentDescription: String? = null,
    isOverImage: Boolean = false,
) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().background(
            if (isOverImage) colors.imageBackdrop.copy(alpha = OVER_IMAGE_ALPHA) else colors.surface,
        ).statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                // In landscape the navigation buttons sit beside the content and would cover the actions.
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                .fillMaxWidth()
                .height(dimens.appBarHeight)
                .padding(horizontal = dimens.spaceTiny),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceTiny),
        ) {
            val onBack = config.onBack
            if (config.close != null) {
                BarIconButton(config.close.icon, config.close.contentDescription, config.close.onClick)
            } else if (onBack != null) {
                BarIconButton(MagnestIcons.ArrowBack, backContentDescription, onClick = onBack)
            } else {
                Spacer(Modifier.width(dimens.spaceMedium))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = config.title,
                    style = MagnestTheme.typography.titleLarge,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (config.subtitle != null) {
                    Text(
                        text = config.subtitle,
                        style = MagnestTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            config.actions.forEach { action ->
                if (action.isDestructive && action.label != null) {
                    BarWord(action.label, action.isEnabled, action.contentDescription, action.onClick)
                } else if (action.label == null) {
                    BarIconButton(action.icon, action.contentDescription, action.onClick, action.isEnabled)
                } else {
                    BarMark(action.icon, action.label, action.contentDescription, action.onClick)
                }
            }
            if (onMenuClick != null) {
                BarIconButton(MagnestIcons.Menu, menuContentDescription, onMenuClick)
            }
        }
        if (!isOverImage) HorizontalDivider(thickness = dimens.borderWidth, color = colors.outline)
    }
}

/** Readable over a bright image, and the image can still be seen. */
private const val OVER_IMAGE_ALPHA = 0.6f

private const val DISABLED_ALPHA = 0.4f

@Composable
private fun BarIconButton(icon: ImageVector, contentDescription: String?, onClick: () -> Unit, isEnabled: Boolean = true) {
    val dimens = MagnestTheme.dimens
    Box(
        modifier = Modifier
            .size(dimens.touchTarget)
            .clip(CircleShape)
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MagnestTheme.colors.onSurface.let { if (isEnabled) it else it.copy(alpha = DISABLED_ALPHA) },
            modifier = Modifier.size(dimens.iconSize),
        )
    }
}

@Composable
private fun BarWord(word: String, isEnabled: Boolean, contentDescription: String?, onClick: () -> Unit) {
    val color = MagnestTheme.colors.errorText
    TextButton(onClick, enabled = isEnabled, modifier = Modifier.semantics { contentDescription?.let { this.contentDescription = it } }) {
        Text(word, style = MagnestTheme.typography.labelLarge, color = if (isEnabled) color else color.copy(alpha = DISABLED_ALPHA))
    }
}

@Composable
private fun BarMark(icon: ImageVector, label: String, contentDescription: String?, onClick: () -> Unit) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Row(
        modifier = Modifier
            .padding(end = dimens.spaceSmall)
            .heightIn(min = dimens.touchTarget)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription?.let { this.contentDescription = it }
                role = Role.Button
                onClick {
                    onClick()
                    true
                }
            }
            .padding(vertical = dimens.spaceTiny)
            .background(colors.primaryContainer, CircleShape)
            .padding(horizontal = dimens.spaceMedium, vertical = dimens.spaceSmall),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceTiny),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(dimens.iconSizeSmall))
        Text(label, style = MagnestTheme.typography.labelLarge, color = colors.primary)
    }
}

@ReferenceWidthPreview
@Composable
private fun AppStatusBarPreview() = MagnestTheme {
    AppStatusBar(
        config = AppStatusBarConfig(
            title = "Details",
            subtitle = "Item 42",
            onBack = {},
            actions = listOf(
                StatusBarAction(MagnestIcons.Refresh, "Refresh") {
                },
                StatusBarAction(MagnestIcons.ArrowUp, "3 images", "3") {},
            ),
        ),
        onMenuClick = {},
    )
}
