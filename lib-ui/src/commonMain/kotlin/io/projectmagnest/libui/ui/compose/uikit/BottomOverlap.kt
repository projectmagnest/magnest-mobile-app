package io.projectmagnest.libui.ui.compose.uikit

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How much of the end of a screen lies behind the host's bottom bar, so that content shows behind its rounded corners. 0 on screens without
 * the bar. Whatever scrolls adds it below its last entry, and whatever lies at the bottom of a screen keeps above it. The kit does this
 * itself: `MagnestFloatingButton`, `MagnestEmptyMessage`, `MagnestBlockingMessageScreen`, and the grid of images.
 */
val LocalBottomOverlap = compositionLocalOf { 0.dp }

/** Below something else in a column: reaches [overlap] over it. */
fun Modifier.overlapAbove(overlap: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val above = overlap.roundToPx().coerceAtMost(placeable.height)
    layout(placeable.width, placeable.height - above) { placeable.place(0, -above) }
}
