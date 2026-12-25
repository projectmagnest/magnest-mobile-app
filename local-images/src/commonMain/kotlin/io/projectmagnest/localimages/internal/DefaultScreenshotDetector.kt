package io.projectmagnest.localimages.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.localimages.ScreenshotDetector
import io.projectmagnest.localimages.readHead

/** What only the platform can tell. Blocking. */
interface ScreenshotSigns {
    /** The file names the camera that took it. */
    fun hasCamera(file: Path): Boolean

    /** Exactly as large as this phone's screen, upright or lying. */
    fun isScreenSize(width: Int, height: Int): Boolean

    /** What the user calls an app; `null` when it is not installed or hidden from this one. */
    fun appName(packageName: String): String?
}

/**
 * A camera in the metadata rules a screenshot out. Without one, any of these is enough: a name like the ones phones give, Samsung's block at
 * the end of the file, or exactly the size of the screen.
 */
@Inject
@ContributesBinding(AppScope::class)
class DefaultScreenshotDetector internal constructor(
    private val signs: ScreenshotSigns,
    private val dispatchers: DispatcherProvider,
) : ScreenshotDetector {

    override suspend fun detect(file: Path, image: LocalImage, name: String?): Screenshot? = withContext(dispatchers.io) {
        if (image.isAnimated || signs.hasCamera(file)) return@withContext null
        val named = ScreenshotName.of(name)
        val block = if (image.format in SCREENSHOT_FORMATS) SamsungBlock.of(file.tail(image.sizeBytes)) else null
        if (named == null && block == null && !image.fillsTheScreen()) return@withContext null
        val app = named?.app ?: (named?.packageName ?: block?.packageName)?.let(signs::appName)
        Screenshot(app?.let(::cleaned))
    }

    private fun LocalImage.fillsTheScreen(): Boolean {
        val width = width ?: return false
        val height = height ?: return false
        return format in SCREENSHOT_FORMATS && signs.isScreenSize(width, height)
    }

    private fun Path.tail(size: Long): String = try {
        SystemFileSystem.source(this).buffered().use { source ->
            source.skip((size - TAIL_BYTES).coerceAtLeast(0))
            source.readHead(TAIL_BYTES).latin()
        }
    } catch (_: IOException) {
        ""
    }

    /** The server refuses a longer name, and with it the image. */
    private fun cleaned(app: String): String? = app.filterNot { it.isISOControl() }.trim().take(MAX_APP_LENGTH).trim().ifEmpty { null }

    private companion object {
        val SCREENSHOT_FORMATS = setOf(ImageFormat.JPEG, ImageFormat.PNG)
        const val TAIL_BYTES = 64 * 1024
        const val MAX_APP_LENGTH = 100
    }
}

/** One character per byte, so that text can be looked for between other data. */
private fun ByteArray.latin(): String = buildString(size) { this@latin.forEach { append((it.toInt() and 0xFF).toChar()) } }
