package io.projectmagnest.saving.domain.frame

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.PixelReader
import kotlin.math.ceil
import kotlin.math.floor

/** @param isSure `false`: the picture was not found, and [rect] is the whole screen without the system's bars. */
data class FoundFrame(val rect: CropRect, val isSure: Boolean)

/** Looks for the picture in a screenshot (MOB-IMG-5). */
interface FrameFinder {
    /** Main-safe. `null` when this phone cannot read the image. */
    suspend fun find(file: Path, image: LocalImage): FoundFrame?
}

/** Heights in pixels. */
data class BarHeights(val top: Int, val bottom: Int)

/** The bars the system draws at the top and the bottom of the screen. */
interface SystemBars {
    /** `null` when an image of this size does not show this phone's screen as it is now. */
    fun of(width: Int, height: Int): BarHeights?
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultFrameFinder internal constructor(
    private val bars: SystemBars,
    private val reader: PixelReader,
    private val dispatchers: DispatcherProvider,
) : FrameFinder {

    override suspend fun find(file: Path, image: LocalImage): FoundFrame? {
        val width = image.width ?: return null
        val height = image.height ?: return null
        val pixels = reader.read(file, SIDE)
        val found = pixels?.let { withContext(dispatchers.default) { PictureSearch(it).find() } }
        if (pixels == null || found == null) return FoundFrame(withoutBars(width, height), isSure = false)
        val scaleX = width.toDouble() / pixels.width
        val scaleY = height.toDouble() / pixels.height
        // Rounded inwards: a line of the app around the picture is worse than a missing line of the picture.
        val rect = CropRect.ofEdges(
            left = ceil(found.left * scaleX).toInt(),
            top = ceil(found.top * scaleY).toInt(),
            right = floor(found.right * scaleX).toInt().coerceAtMost(width),
            bottom = floor(found.bottom * scaleY).toInt().coerceAtMost(height),
        )
        return FoundFrame(rect, isSure = true)
    }

    private fun withoutBars(width: Int, height: Int): CropRect {
        val bars = bars.of(width, height) ?: minOf(width, height).let { BarHeights((it * USUAL_TOP).toInt(), (it * USUAL_BOTTOM).toInt()) }
        val top = bars.top.coerceIn(0, height / 4)
        return CropRect.ofEdges(0, top, width, height - bars.bottom.coerceIn(0, height / 4))
    }

    private companion object {
        /** Half of a usual screen: exact to two pixels. */
        const val SIDE = 1200

        /** Parts of the screen's shorter side, for screenshots of other phones. */
        const val USUAL_TOP = 0.085
        const val USUAL_BOTTOM = 0.045
    }
}
