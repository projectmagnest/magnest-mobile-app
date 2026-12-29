package io.projectmagnest.images.ui

import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp

/** Columns of equal width as in the web app: at least two, more only when each is at least [minWidth] wide. @param onCounted how many there are. */
internal class ImageColumns(private val minWidth: Dp, private val onCounted: (Int) -> Unit) : StaggeredGridCells {

    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): IntArray =
        columnWidths(availableSize, spacing, minWidth.roundToPx()).also { onCounted(it.size) }

    // The grid measures itself anew for other columns only.
    override fun equals(other: Any?) = other is ImageColumns && other.minWidth == minWidth
    override fun hashCode() = minWidth.hashCode()
}

internal fun columnWidths(available: Int, spacing: Int, minWidth: Int): IntArray {
    val count = ((available + spacing) / (minWidth + spacing)).coerceAtLeast(MIN_COLUMNS)
    val forImages = (available - spacing * (count - 1)).coerceAtLeast(0)
    // The pixels that are left over go to the first columns.
    return IntArray(count) { forImages / count + if (it < forImages % count) 1 else 0 }
}

internal const val MIN_COLUMNS = 2
