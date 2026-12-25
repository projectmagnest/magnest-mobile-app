package io.projectmagnest.localimages

import kotlinx.io.files.Path

/**
 * An image file on the phone.
 *
 * @param width as the image is shown, turned the right way up; `null` when this phone cannot read the format (AVIF before Android 12).
 * @param isAnimated it moves, so it can be neither cropped nor compressed.
 */
data class LocalImage(val format: ImageFormat, val sizeBytes: Long, val width: Int?, val height: Int?, val isAnimated: Boolean) {
    val pixels: Long? get() = if (width == null || height == null) null else width.toLong() * height
}

/** Finds out what a file is. Reads headers only: nothing is unpacked, so a small file cannot fill the memory. */
interface ImageInspector {

    /** `null` when [file] is no image Magnest knows, or is damaged so badly that its header makes no sense. Never throws for a bad file. */
    suspend fun inspect(file: Path): LocalImage?
}
