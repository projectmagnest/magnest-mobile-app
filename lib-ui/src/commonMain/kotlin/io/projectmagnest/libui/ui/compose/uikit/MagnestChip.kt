package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** A way to take the thing away. @param label read out, such as "Remove from Mountains". */
data class ChipRemoval(val label: String, val isBusy: Boolean = false, val isEnabled: Boolean = true, val onClick: () -> Unit)

/** A tap on the name. @param label read out, such as "Move to section". */
data class ChipAction(val label: String, val isEnabled: Boolean = true, val onClick: () -> Unit)

/** The name of something that belongs to the thing on screen. **Stateless.** */
@Composable
fun MagnestChip(text: String, modifier: Modifier = Modifier, action: ChipAction? = null, removal: ChipRemoval? = null) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Row(
        modifier = modifier
            .heightIn(min = dimens.buttonHeightSmall)
            .background(colors.surfaceVariant, CircleShape)
            .border(dimens.borderWidth, colors.outline, CircleShape)
            .clip(CircleShape)
            .then(
                if (action == null) {
                    Modifier
                } else {
                    Modifier.clickable(action.isEnabled, onClickLabel = action.label, role = Role.Button, onClick = action.onClick)
                },
            )
            .padding(start = dimens.spaceMedium, end = if (removal == null) dimens.spaceMedium else dimens.spaceTiny),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MagnestTheme.typography.bodyMedium,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).padding(vertical = dimens.spaceSmall),
        )
        if (removal != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(dimens.buttonHeightSmall)
                    .clip(CircleShape)
                    .clickable(
                        enabled = removal.isEnabled && !removal.isBusy,
                        onClickLabel = removal.label,
                        role = Role.Button,
                        onClick = removal.onClick,
                    ),
            ) {
                if (removal.isBusy) {
                    MagnestLoader(colors.primary, diameter = dimens.iconSizeSmall)
                } else {
                    val tint = if (removal.isEnabled) colors.textSecondary else colors.textTertiary
                    Icon(MagnestIcons.Close, removal.label, Modifier.size(dimens.iconSizeSmall), tint)
                }
            }
        }
    }
}

@ReferenceWidthPreview
@Composable
private fun MagnestChipPreview() = MagnestTheme { MagnestChip("Mountains", removal = ChipRemoval("Remove") {}) }
