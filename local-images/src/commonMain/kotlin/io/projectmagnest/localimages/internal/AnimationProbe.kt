package io.projectmagnest.localimages.internal

import kotlinx.io.EOFException
import kotlinx.io.Source
import kotlinx.io.readByteArray
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.brands
import io.projectmagnest.localimages.readHead
import io.projectmagnest.localimages.text

/** Whether an image moves, from the structure of the file alone. A file that ends early counts as a still image. */
internal object AnimationProbe {

    /** @param source at the start of the file. */
    fun isAnimated(format: ImageFormat, source: Source): Boolean = try {
        when (format) {
            ImageFormat.JPEG, ImageFormat.HEIC -> false
            ImageFormat.AVIF -> source.readHead(ImageFormat.HEAD_BYTES).brands().first() == "avis"
            ImageFormat.WEBP -> source.readByteArray(WEBP_FLAGS + 1).let {
                it.text(12, 4) == "VP8X" &&
                    it[WEBP_FLAGS].toInt() and WEBP_ANIMATED != 0
            }
            ImageFormat.PNG -> pngHasAnimation(source)
            ImageFormat.GIF -> gifHasSecondFrame(source)
        }
    } catch (_: EOFException) {
        false
    }

    /** `acTL` has to come before the image data. */
    private fun pngHasAnimation(source: Source): Boolean {
        source.skip(PNG_SIGNATURE)
        while (true) {
            val length = source.readInt().toLong() and UNSIGNED_INT
            when (source.readByteArray(4).decodeToString()) {
                "acTL" -> return true
                "IDAT", "IEND" -> return false
            }
            source.skip(length + PNG_CHECKSUM)
        }
    }

    private fun gifHasSecondFrame(source: Source): Boolean {
        source.skip(GIF_SIZE_END)
        source.skipColorTable(source.readByte().toInt())
        source.skip(2)
        var frames = 0
        while (true) {
            when (source.readByte().toInt() and 0xFF) {
                GIF_EXTENSION -> source.skip(1)
                GIF_IMAGE -> {
                    if (++frames > 1) return true
                    source.skip(8)
                    source.skipColorTable(source.readByte().toInt())
                    source.skip(1)
                }
                else -> return false
            }
            source.skipBlocks()
        }
    }

    private fun Source.skipColorTable(flags: Int) {
        if (flags and 0x80 != 0) skip(3L shl ((flags and 0x07) + 1))
    }

    private fun Source.skipBlocks() {
        while (true) {
            val length = readByte().toLong() and 0xFF
            if (length == 0L) return
            skip(length)
        }
    }

    private const val WEBP_FLAGS = 20
    private const val WEBP_ANIMATED = 0x02
    private const val PNG_SIGNATURE = 8L
    private const val PNG_CHECKSUM = 4L
    private const val UNSIGNED_INT = 0xFFFFFFFFL
    private const val GIF_SIZE_END = 10L
    private const val GIF_EXTENSION = 0x21
    private const val GIF_IMAGE = 0x2C
}
