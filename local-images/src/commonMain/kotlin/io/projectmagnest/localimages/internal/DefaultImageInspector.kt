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
import io.projectmagnest.localimages.ImageInspector
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.readHead

/** The platform reads the header. Blocking. */
interface SizeReader {
    /** Width and height as the image is shown; `null` when the platform cannot read this file. */
    fun read(file: Path): Pair<Int, Int>?
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultImageInspector internal constructor(
    private val sizes: SizeReader,
    private val dispatchers: DispatcherProvider,
) : ImageInspector {

    override suspend fun inspect(file: Path): LocalImage? = withContext(dispatchers.io) {
        try {
            val sizeBytes = SystemFileSystem.metadataOrNull(file)?.size ?: return@withContext null
            val head = SystemFileSystem.source(file).buffered().use { it.readHead(ImageFormat.HEAD_BYTES) }
            val format = ImageFormat.of(head) ?: return@withContext null
            val size = sizes.read(file)
            // Every Android this app runs on reads these; AVIF came later, and HEIC needs a decoder the phone may lack.
            if (size == null && format != ImageFormat.AVIF && format != ImageFormat.HEIC) return@withContext null
            val isAnimated = SystemFileSystem.source(file).buffered().use { AnimationProbe.isAnimated(format, it) }
            LocalImage(format, sizeBytes, size?.first, size?.second, isAnimated)
        } catch (_: IOException) {
            null
        }
    }
}
