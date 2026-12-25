package io.projectmagnest.localimages.internal

import android.graphics.Bitmap
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import kotlinx.io.IOException
import kotlinx.io.files.Path
import io.projectmagnest.localimages.CropRect
import kotlin.math.sqrt

/**
 * Cuts a part out of an image without unpacking the rest: the part is read in strips and drawn, turned upright, into the result. So a large
 * photo needs the memory of its cropped part and of one strip.
 */
internal object StripCutter {

    private const val STRIP_PIXELS = 8_000_000

    /** Pixels around a strip that the scaling looks at, so that no seam is seen. */
    private const val MARGIN = 2

    /** @throws IOException also when the file is not what it seemed to be. */
    fun cut(source: Path, crop: CropRect, maxPixels: Long): Bitmap {
        val exif = ExifInterface(source.toString())
        val decoder = open(source)
        try {
            val stored = StoredArea.of(crop, exif.isFlipped, exif.rotationDegrees, decoder.width, decoder.height)
                ?: throw IOException("the frame lies outside of the image")
            return draw(decoder, stored, crop, maxPixels, exif)
        } finally {
            decoder.recycle()
        }
    }

    private fun open(source: Path): BitmapRegionDecoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        BitmapRegionDecoder.newInstance(source.toString())
    } else {
        @Suppress("DEPRECATION")
        BitmapRegionDecoder.newInstance(source.toString(), false)
    } ?: throw IOException("the image cannot be read in parts")

    private fun draw(decoder: BitmapRegionDecoder, stored: CropRect, crop: CropRect, maxPixels: Long, exif: ExifInterface): Bitmap {
        val scale = minOf(1.0, sqrt(maxPixels.toDouble() / crop.pixels)).toFloat()
        val matrix = Matrix().apply {
            // From the middle of the stored part to the middle of the upright one.
            postTranslate(-stored.left - stored.width / 2f, -stored.top - stored.height / 2f)
            if (exif.isFlipped) postScale(-1f, 1f)
            postRotate(exif.rotationDegrees.toFloat())
            postTranslate(crop.width / 2f, crop.height / 2f)
            postScale(scale, scale)
        }
        var result: Bitmap? = null
        var canvas: Canvas? = null
        val paint = Paint(if (scale < 1) Paint.FILTER_BITMAP_FLAG else 0)
        val rows = (STRIP_PIXELS / stored.width).coerceAtLeast(1)
        for (top in stored.top until stored.bottom step rows) {
            val bottom = minOf(top + rows, stored.bottom)
            val area = Rect(
                stored.left,
                (top - MARGIN).coerceAtLeast(stored.top),
                stored.right,
                (bottom + MARGIN).coerceAtMost(stored.bottom),
            )
            val strip = decoder.decodeRegion(area, null) ?: throw IOException("a part of the image cannot be read")
            val target = canvas ?: Bitmap.createBitmap(
                (crop.width * scale).toInt().coerceAtLeast(1),
                (crop.height * scale).toInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
                strip.hasAlpha(),
                strip.colorSpace ?: ColorSpace.get(ColorSpace.Named.SRGB),
            ).let { bitmap ->
                result = bitmap
                Canvas(bitmap).apply { concat(matrix) }.also { canvas = it }
            }
            target.save()
            target.clipRect(stored.left, top, stored.right, bottom)
            target.drawBitmap(strip, area.left.toFloat(), area.top.toFloat(), paint)
            target.restore()
            strip.recycle()
        }
        return result ?: throw IOException("the frame is empty")
    }
}
