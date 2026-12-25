package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** One main part of the app. */
@Immutable
data class BottomBarItem(val label: String, val icon: ImageVector, val isSelected: Boolean, val onClick: () -> Unit)

/** The bar with the main parts of the app. The host draws it once, below the `NavHost`; it keeps clear of the system's bar itself. */
@Composable
fun MagnestBottomBar(items: List<BottomBarItem>, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Column(modifier.fillMaxWidth().background(colors.surface).navigationBarsPadding()) {
        HorizontalDivider(thickness = dimens.borderWidth, color = colors.outline)
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            items.forEach { item ->
                val color = if (item.isSelected) colors.primary else colors.textSecondary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .selectable(selected = item.isSelected, role = Role.Tab, onClick = item.onClick)
                        .heightIn(min = dimens.touchTarget)
                        .padding(vertical = dimens.spaceSmall),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(dimens.spaceTiny),
                ) {
                    Icon(item.icon, contentDescription = null, tint = color, modifier = Modifier.size(dimens.iconSize))
                    Text(item.label, style = MagnestTheme.typography.labelSmall, color = color)
                }
            }
        }
    }
}

@ReferenceWidthPreview
@Composable
private fun MagnestBottomBarPreview() = MagnestTheme {
    MagnestBottomBar(
        listOf(
            BottomBarItem("Library", MagnestIcons.Grid, isSelected = true) {},
            BottomBarItem("Settings", MagnestIcons.Settings, isSelected = false) {},
        ),
    )
}
