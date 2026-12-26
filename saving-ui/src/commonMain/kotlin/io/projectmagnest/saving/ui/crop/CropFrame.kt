package io.projectmagnest.saving.ui.crop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.projectmagnest.localimages.CropRect
import kotlin.math.roundToInt

/** What of the frame a finger moves: a corner or an edge. -1 is left or top, 1 is right or bottom, 0 stays where it is. */
enum class CropHandle(val horizontal: Int, val vertical: Int) {
    TOP_LEFT(-1, -1),
    TOP_RIGHT(1, -1),
    BOTTOM_LEFT(-1, 1),
    BOTTOM_RIGHT(1, 1),
    LEFT(-1, 0),
    TOP(0, -1),
    RIGHT(1, 0),
    BOTTOM(0, 1),
    ;

    val isCorner: Boolean get() = horizontal != 0 && vertical != 0

    /** Where it lies on [frame]; an edge in its middle. */
    fun on(frame: Rect) = Offset(
        when (horizontal) {
            -1 -> frame.left
            1 -> frame.right
            else -> frame.center.x
        },
        when (vertical) {
            -1 -> frame.top
            1 -> frame.bottom
            else -> frame.center.y
        },
    )

    companion object {
        /** The nearest corner within [reach] of [finger], else an edge. `null`: the finger means something else. */
        fun at(finger: Offset, frame: Rect, reach: Float): CropHandle? {
            val corner = entries.filter { it.isCorner }.minBy { (it.on(frame) - finger).getDistance() }
            if ((corner.on(frame) - finger).getDistance() <= reach) return corner
            return entries.filterNot { it.isCorner }
                .map { it to it.distance(finger, frame) }
                .filter { (_, distance) -> distance <= reach }
                .minByOrNull { (_, distance) -> distance }?.first
        }
    }

    /** From an edge, anywhere along it. */
    private fun distance(finger: Offset, frame: Rect): Float {
        val isBeside = if (horizontal != 0) finger.y in frame.top..frame.bottom else finger.x in frame.left..frame.right
        if (!isBeside) return Float.POSITIVE_INFINITY
        val way = finger - on(frame)
        return kotlin.math.abs(if (horizontal != 0) way.x else way.y)
    }
}

/**
 * The frame after [handle] was moved to [x], [y], in pixels of an image of [width] x [height]. The other sides stay, and the frame neither
 * leaves the image nor becomes too small to be moved again.
 */
internal fun CropRect.moved(handle: CropHandle, x: Float, y: Float, width: Int, height: Int): CropRect {
    val least = maxOf(width, height) / LEAST_PART
    val leastWidth = least.coerceIn(1, width)
    val leastHeight = least.coerceIn(1, height)
    return CropRect.ofEdges(
        left = if (handle.horizontal < 0) x.roundToInt().coerceIn(0, maxOf(0, right - leastWidth)) else left,
        top = if (handle.vertical < 0) y.roundToInt().coerceIn(0, maxOf(0, bottom - leastHeight)) else top,
        right = if (handle.horizontal > 0) x.roundToInt().coerceIn(minOf(width, left + leastWidth), width) else right,
        bottom = if (handle.vertical > 0) y.roundToInt().coerceIn(minOf(height, top + leastHeight), height) else bottom,
    )
}

private const val LEAST_PART = 20
