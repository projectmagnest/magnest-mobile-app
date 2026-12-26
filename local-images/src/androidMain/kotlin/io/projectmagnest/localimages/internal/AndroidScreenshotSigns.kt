package io.projectmagnest.localimages.internal

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.exifinterface.media.ExifInterface
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.IOException
import kotlinx.io.files.Path

@Inject
@ContributesBinding(AppScope::class)
class AndroidScreenshotSigns internal constructor(private val context: Context) : ScreenshotSigns {

    override fun hasCamera(file: Path): Boolean = try {
        val exif = ExifInterface(file.toString())
        CAMERA_TAGS.any { !exif.getAttribute(it).isNullOrBlank() }
    } catch (_: IOException) {
        false
    }

    /** Also the resolutions the user can switch the screen to: the screenshot may be older than the last switch. */
    override fun isScreenSize(width: Int, height: Int): Boolean {
        val screens = context.getSystemService(DisplayManager::class.java).displays.flatMap { display ->
            display.supportedModes.map { it.physicalWidth to it.physicalHeight } + display.currentSize()
        }
        return screens.any { it == width to height || it == height to width }
    }

    /** The current size without a window: `WindowMetrics` needs one, and the images may arrive before it is there. */
    @Suppress("DEPRECATION")
    private fun Display.currentSize(): Pair<Int, Int> = Point().also(::getRealSize).let { it.x to it.y }

    override fun appName(packageName: String): String? = try {
        val packages = context.packageManager
        packages.getApplicationLabel(packages.getApplicationInfo(packageName, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        // Android hides most apps from each other, and asking for more is not worth a name.
        null
    }

    private companion object {
        val CAMERA_TAGS = listOf(ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL)
    }
}
