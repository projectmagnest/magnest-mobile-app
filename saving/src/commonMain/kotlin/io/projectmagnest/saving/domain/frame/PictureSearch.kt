package io.projectmagnest.saving.domain.frame

import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.Pixels
import kotlin.math.abs

/**
 * Measures where the picture lies in a screenshot of an app: between two horizontal edges, with the plain colour of the app on their outer
 * sides. No guess is better than a wrong one, so every doubt gives `null`.
 */
internal class PictureSearch(private val pixels: Pixels) {

    private val width = pixels.width
    private val height = pixels.height

    /** An edge between the rows [row] - 1 and [row]. @param above the plain colour over it; [below] the one under it; `null`: not plain. */
    private class Edge(val row: Int, val above: Int?, val below: Int?)

    private class Block(val top: Edge, val bottom: Edge) {
        val rows = bottom.row - top.row
    }

    fun find(): CropRect? {
        if (width < LEAST_SIDE || height < LEAST_SIDE) return null
        val edges = listOf(Edge(0, null, null)) + edges() + Edge(height, null, null)
        val blocks = edges.zipWithNext(::Block).filter { plainShare(it) < MOSTLY_PLAIN }.sortedByDescending { it.rows }
        val best = blocks.firstOrNull() ?: return null
        val next = blocks.getOrNull(1)?.rows ?: 0
        // Different colours: one edge may lie inside of the picture, such as a horizon.
        val app = best.top.above ?: return null
        val under = best.bottom.below ?: return null
        val isClear = best.rows >= height * LEAST_PART && best.rows >= next * CLEARLY_TALLER &&
            isNear(app, under) && plainShare(best) < ALMOST_PLAIN
        return if (isClear) withoutMargins(best, app) else null
    }

    private fun color(x: Int, y: Int) = pixels.colors[y * width + x]

    /** Where most of the width changes at once and one side is plain. */
    private fun edges(): List<Edge> {
        val changes = IntArray(height) { y -> if (y == 0) 0 else (0 until width).count { x -> !isNear(color(x, y - 1), color(x, y)) } }
        val found = mutableListOf<Edge>()
        var y = 1
        while (y < height) {
            // Reducing the image can spread one edge over two rows.
            val spread = if (y + 1 < height) (0 until width).count { x -> !isNear(color(x, y - 1), color(x, y + 1)) } else 0
            if (maxOf(changes[y], spread) < width * MOST_OF_WIDTH) {
                y++
                continue
            }
            val row = if (y + 1 < height && changes[y + 1] > changes[y]) y + 1 else y
            val above = plainColor(row - DISTANCE - STRIP, row - DISTANCE)?.takeIf { fills(row - 2, it) }
            val below = plainColor(row + DISTANCE, row + DISTANCE + STRIP)?.takeIf { fills(row + 1, it) }
            // Exactly where the plain colour ends or begins.
            val exact = when {
                above != null -> (row - 1..row + 1).firstOrNull { !fills(it, above) }
                below != null -> (row - 1..row + 1).firstOrNull { fills(it, below) }
                else -> null
            }
            if (exact != null) found += Edge(exact, above, below)
            y = row + DISTANCE
        }
        return found
    }

    /** The one colour of the rows [from] until [until]; `null` when there are others, too. */
    private fun plainColor(from: Int, until: Int): Int? {
        if (from < 0 || until > height) return null
        val candidate = color(width / 2, from)
        val others = (from until until).sumOf { y -> (0 until width).count { x -> !isNear(candidate, color(x, y)) } }
        return candidate.takeIf { others <= (until - from) * width * FEW }
    }

    /** The plain side begins right at the edge. Without this, rows inside of a lively picture would be edges, too. */
    private fun fills(row: Int, color: Int) = (0 until width).count { x -> isNear(color, color(x, row)) } >= width * NEARLY_ALL

    /** How much of a block has its most frequent colour. */
    private fun plainShare(block: Block): Double {
        val counts = IntArray(COLORS)
        for (i in block.top.row * width until block.bottom.row * width) counts[coarse(pixels.colors[i])]++
        return counts.max().toDouble() / (block.rows * width).coerceAtLeast(1)
    }

    private fun withoutMargins(block: Block, app: Int): CropRect? {
        // The edge rows can be a mixture of both sides.
        val top = block.top.row + 1
        val bottom = block.bottom.row - 1
        fun isMargin(x: Int) = (top until bottom).count { y -> !isNear(app, color(x, y)) } <= (bottom - top) * FEW
        val left = (0 until width).firstOrNull { !isMargin(it) } ?: return null
        val right = (width - 1 downTo left).first { !isMargin(it) } + 1
        if (right - left < width * LEAST_PART) return null
        return CropRect.ofEdges(left, top, right, bottom)
    }

    private fun isNear(a: Int, b: Int) = abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) <= TOLERANCE &&
        abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) <= TOLERANCE && abs((a and 0xFF) - (b and 0xFF)) <= TOLERANCE

    /** 4096 colours: 16 steps of red, green and blue. */
    private fun coarse(color: Int) = (color shr 20 and 0xF shl 8) or (color shr 12 and 0xF shl 4) or (color shr 4 and 0xF)

    private companion object {
        const val LEAST_SIDE = 50
        const val TOLERANCE = 12
        const val COLORS = 4096
        const val MOST_OF_WIDTH = 0.6
        const val FEW = 0.03
        const val NEARLY_ALL = 0.8

        /** Rows between an edge and the strip that has to be plain: JPEG blurs the first ones. */
        const val DISTANCE = 3
        const val STRIP = 4
        const val MOSTLY_PLAIN = 0.6
        const val ALMOST_PLAIN = 0.45
        const val LEAST_PART = 0.15
        const val CLEARLY_TALLER = 1.5
    }
}
