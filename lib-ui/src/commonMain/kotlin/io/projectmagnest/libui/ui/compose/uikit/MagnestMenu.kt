package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** @param isDestructive takes something away; it is shown in the colour of errors. */
data class MagnestMenuItem(val text: String, val icon: ImageVector, val isDestructive: Boolean = false, val onClick: () -> Unit)

/** What can be done with the thing it is anchored to: place it in the same `Box`. Choosing an item closes it. **Stateless.** */
@Composable
fun MagnestMenu(isOpen: Boolean, items: List<MagnestMenuItem>, onDismiss: () -> Unit) {
    val colors = MagnestTheme.colors
    val dimens = MagnestTheme.dimens
    DropdownMenu(
        expanded = isOpen,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(dimens.radiusMedium),
        containerColor = colors.neutralContainer,
        border = BorderStroke(dimens.borderWidth, colors.outline),
    ) {
        items.forEach { item ->
            val color = if (item.isDestructive) colors.errorText else colors.onNeutralContainer
            DropdownMenuItem(
                text = { Text(item.text, style = MagnestTheme.typography.bodyMedium, color = color) },
                leadingIcon = { Icon(item.icon, contentDescription = null, tint = color, modifier = Modifier.size(dimens.iconSizeSmall)) },
                onClick = {
                    onDismiss()
                    item.onClick()
                },
            )
        }
    }
}
