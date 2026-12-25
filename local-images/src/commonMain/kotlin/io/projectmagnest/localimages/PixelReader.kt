package io.projectmagnest.localimages

import kotlinx.io.files.Path

/** The colours of a reduced copy, row by row, as `0xAARRGGBB`. */
class Pixels(val width: Int, val height: Int, val colors: IntArray)

/** Unpacks a small copy of an image, to measure something in it. */
interface PixelReader {
    /** Main-safe. Upright. `null` when the phone cannot read the image. @param side the longest side of the copy, in pixels. */
    suspend fun read(file: Path, side: Int): Pixels?
}
