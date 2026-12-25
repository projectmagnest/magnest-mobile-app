package io.projectmagnest.localimages.internal

import android.graphics.ImageDecoder
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.files.Path
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.localimages.PixelReader
import io.projectmagnest.localimages.Pixels
import java.io.File

@Inject
@ContributesBinding(AppScope::class)
class AndroidPixelReader internal constructor(private val dispatchers: DispatcherProvider) : PixelReader {

    override suspend fun read(file: Path, side: Int): Pixels? = withContext(dispatchers.io) {
        try {
            unpack(File(file.toString()), side)
        } catch (_: IOException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun unpack(file: File, side: Int): Pixels {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = side.toFloat() / maxOf(info.size.width, info.size.height)
            if (scale < 1) {
                decoder.setTargetSize(
                    (info.size.width * scale).toInt().coerceAtLeast(1),
                    (info.size.height * scale).toInt().coerceAtLeast(1),
                )
            }
        }
        val colors = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(colors, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return Pixels(bitmap.width, bitmap.height, colors).also { bitmap.recycle() }
    }
}
