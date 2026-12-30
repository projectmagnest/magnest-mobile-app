package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/**
 * The one main action of a screen, above its list. Leave room below the last entry of the list, `dimens.floatingButton` and twice
 * `dimens.screenEdge`, so that the button never covers it for good. It keeps above
 * the bottom bar, and moves up while the host shows a message at the bottom.
 */
@Composable
fun MagnestFloatingButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    val covered by animateDpAsState(LocalBottomMessageSpace.current?.covered ?: 0.dp)
    FloatingActionButton(
        onClick = onClick,
        shape = RoundedCornerShape(dimens.radiusLarge),
        containerColor = MagnestTheme.colors.primary,
        contentColor = MagnestTheme.colors.onPrimary,
        modifier = modifier.padding(bottom = LocalBottomOverlap.current).offset {
            IntOffset(0, -covered.roundToPx())
        }.size(dimens.floatingButton),
    ) {
        Icon(icon, contentDescription, Modifier.size(dimens.iconSize))
    }
}

@ReferenceWidthPreview
@Composable
private fun MagnestFloatingButtonPreview() = MagnestTheme { MagnestFloatingButton(MagnestIcons.Plus, "Add images", {}) }
