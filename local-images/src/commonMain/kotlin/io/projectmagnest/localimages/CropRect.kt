package io.projectmagnest.localimages

/** The part of an image to keep, in pixels of the image as it is shown, turned the right way up. */
data class CropRect(val left: Int, val top: Int, val width: Int, val height: Int) {
    val right: Int get() = left + width
    val bottom: Int get() = top + height
    val pixels: Long get() = width.toLong() * height

    companion object {
        fun ofEdges(left: Int, top: Int, right: Int, bottom: Int) = CropRect(left, top, right - left, bottom - top)
        fun whole(width: Int, height: Int) = CropRect(0, 0, width, height)
    }
}
