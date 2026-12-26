package io.projectmagnest.localimages.internal

import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.files.Path
import java.io.IOException

@Inject
@ContributesBinding(AppScope::class)
class AndroidSizeReader internal constructor() : SizeReader {

    override fun read(file: Path): Pair<Int, Int>? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.toString(), bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        return if (isLyingOnItsSide(file)) bounds.outHeight to bounds.outWidth else bounds.outWidth to bounds.outHeight
    }

    private fun isLyingOnItsSide(file: Path): Boolean = try {
        ExifInterface(file.toString()).rotationDegrees % 180 != 0
    } catch (_: IOException) {
        false
    }
}
