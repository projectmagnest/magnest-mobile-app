package io.projectmagnest.localimages

import kotlinx.io.files.Path

/** Makes new files out of an image. Main-safe; `false` when the phone cannot read the image or has no room, and [target] is then gone. */
interface ImageRenderer {

    /** A small upright JPEG for lists. @param side its longest side, in pixels. */
    suspend fun thumbnail(source: Path, target: Path, side: Int): Boolean

    /**
     * The whole image as a JPEG of quality 95, upright, with its colours and with date, place and camera. For HEIC, which the server does
     * not take.
     */
    suspend fun toJpeg(source: Path, target: Path): Boolean

    /**
     * Only [crop] of the image, upright, with its colours and with date, place and camera; nothing else of the file comes along. PNG stays
     * PNG, a transparent image becomes one, everything else is a JPEG of quality 95. A very large part is scaled down to 50 megapixels.
     */
    suspend fun crop(source: Path, target: Path, crop: CropRect): Boolean
}
