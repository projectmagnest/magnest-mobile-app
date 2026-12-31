package io.projectmagnest.libui.ui.compose.uikit

import kotlin.math.roundToInt

/** The sizes of the bottom bar in the design, in pixels. Those that may shrink have a smallest value. */
internal data class BottomBarSizes(
    val circle: Int,
    val icon: Int,
    val iconToLabel: Int,
    val edge: Int,
    val minEdge: Int,
    val pillStart: Int,
    val pillEnd: Int,
    val minPillSide: Int,
    val minGap: Int,
    val maxRow: Int,
)

/** Where one part lies, from the start of the bar. */
internal data class BottomBarSlot(val x: Int, val width: Int)

/**
 * What the parts of the bar get on a screen of a certain width. It is worked out for the longest name, whichever part is selected, so the
 * edges stay where they are when the user switches.
 *
 * If the design's sizes do not fit, the sides of the bar shrink first, then the padding of the pill. Only then a name is shortened.
 *
 * @property labels the width of every name.
 */
internal class BottomBarFit private constructor(
    private val width: Int,
    private val sizes: BottomBarSizes,
    val edge: Int,
    val pillStart: Int,
    val pillEnd: Int,
    val labels: List<Int>,
) {
    /** The row with the parts, without the sides of the bar. */
    private val row = minOf(width - 2 * edge, sizes.maxRow).coerceAtLeast(0)

    /** The start of the icon, which lies in the middle of a circle. */
    fun iconStart(progress: Float): Int = lerp((sizes.circle - sizes.icon) / 2, pillStart, progress)

    /** @param progress of every part, from 0, a circle, to 1, the pill. Several can be on their way when the user taps quickly. */
    fun slots(progress: List<Float>): List<BottomBarSlot> {
        val count = labels.size
        val wanted = labels.mapIndexed { index, label ->
            val pill = pillStart + sizes.icon + sizes.iconToLabel + label + pillEnd
            ((pill - sizes.circle) * progress[index]).coerceAtLeast(0f)
        }
        // Together they never need more than there is: nothing is pushed off the screen.
        val room = (row - count * sizes.circle - (count - 1) * sizes.minGap).coerceAtLeast(0).toFloat()
        val share = if (wanted.sum() > room) room / wanted.sum() else 1f
        val widths = wanted.map { sizes.circle + (it * share).toInt() }
        val gap = if (count > 1) (row - widths.sum()).toFloat() / (count - 1) else 0f
        val start = (width - row) / 2
        var before = 0
        return widths.mapIndexed { index, part ->
            BottomBarSlot(x = start + before + (gap * index).roundToInt(), width = part).also { before += part }
        }
    }

    companion object {
        /** @param labels the width every name has when it is not shortened. */
        fun of(width: Int, labels: List<Int>, sizes: BottomBarSizes): BottomBarFit {
            val fixed = (labels.size - 1) * (sizes.circle + sizes.minGap) + sizes.icon + sizes.iconToLabel
            val forSides = width - fixed - (labels.maxOrNull() ?: 0)
            val pillSides = sizes.pillStart + sizes.pillEnd
            val edge = ((forSides - pillSides) / 2).coerceIn(sizes.minEdge, sizes.edge)
            val sides = (forSides - 2 * edge).coerceIn(2 * sizes.minPillSide, pillSides)
            // Both sides of the pill shrink evenly, each down to the same smallest value.
            val shrunk = (sides - 2 * sizes.minPillSide).toFloat() / (pillSides - 2 * sizes.minPillSide)
            val start = lerp(sizes.minPillSide, sizes.pillStart, shrunk)
            val forLabel = (width - 2 * edge - fixed - sides).coerceAtLeast(0)
            return BottomBarFit(width, sizes, edge, start, sides - start, labels.map { minOf(it, forLabel) })
        }
    }
}

private fun lerp(from: Int, to: Int, progress: Float): Int = (from + (to - from) * progress).roundToInt()
