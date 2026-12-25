package io.projectmagnest.localimages.internal

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.exifinterface.media.ExifInterface
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.files.Path
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.localimages.ImageRenderer
import java.io.File
import java.io.FileOutputStream

/** `ImageDecoder` turns the picture upright and keeps its colour space, which `compress` writes into the file. */
@Inject
@ContributesBinding(AppScope::class)
class AndroidImageRenderer internal constructor(private val dispatchers: DispatcherProvider) : ImageRenderer {

    private val logTag = logTag()

    override suspend fun thumbnail(source: Path, target: Path, side: Int): Boolean = render(target) {
        val bitmap = decode(source) { width, height ->
            val scale = side.toFloat() / maxOf(width, height)
            if (scale < 1) setTargetSize((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
        }
        write(bitmap, target, THUMBNAIL_QUALITY)
    }

    override suspend fun toJpeg(source: Path, target: Path): Boolean = render(target) {
        write(decode(source) { _, _ -> }, target, QUALITY)
        copyMetadata(source, target)
    }

    private suspend fun render(target: Path, block: () -> Unit): Boolean = withContext(dispatchers.io) {
        val failure = try {
            block()
            null
        } catch (e: IOException) {
            e
        } catch (e: IllegalArgumentException) {
            e
        } catch (e: OutOfMemoryError) {
            // Bitmaps lie outside of the app's heap: this one did not fit, the app itself is fine.
            e
        }
        if (failure != null) {
            // Only the kind: the message can name the file.
            Reporter.warn("an image could not be drawn: ${failure::class.simpleName}", where = logTag)
            File(target.toString()).delete()
        }
        failure == null
    }

    private fun decode(source: Path, configure: ImageDecoder.(width: Int, height: Int) -> Unit): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(source.toString()))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.configure(info.size.width, info.size.height)
        }

    private fun write(bitmap: Bitmap, target: Path, quality: Int) {
        val isWritten = try {
            FileOutputStream(target.toString()).use { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        } finally {
            bitmap.recycle()
        }
        if (!isWritten) throw IOException("the image could not be written")
    }

    private fun copyMetadata(source: Path, target: Path) {
        val from = ExifInterface(source.toString())
        val to = ExifInterface(target.toString())
        KEPT_TAGS.forEach { tag -> from.getAttribute(tag)?.let { to.setAttribute(tag, it) } }
        to.saveAttributes()
    }

    private companion object {
        const val QUALITY = 95
        const val THUMBNAIL_QUALITY = 85

        /** Date, place and camera. Not the orientation: the picture is upright now. */
        val KEPT_TAGS = listOf(
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_LENS_MAKE,
            ExifInterface.TAG_LENS_MODEL,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
            ExifInterface.TAG_FLASH,
            ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_ARTIST,
            ExifInterface.TAG_COPYRIGHT,
            ExifInterface.TAG_IMAGE_DESCRIPTION,
        )
    }
}
