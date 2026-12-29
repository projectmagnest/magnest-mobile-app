package io.projectmagnest.item.domain.export

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ImageConversion
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.StoredImageResult
import io.projectmagnest.content.StoredImages
import io.projectmagnest.content.di.ContentScope
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlin.time.Duration.Companion.seconds

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<ImageExport>())
class DefaultImageExport internal constructor(
    private val stored: StoredImages,
    private val copies: SharedCopies,
    private val gallery: PhoneGallery,
    private val session: ContentSession,
    private val changes: ContentChanges,
    private val dispatchers: DispatcherProvider,
    @param:ContentScope private val scope: CoroutineScope,
) : ImageExport {

    private val logTag = logTag()
    private val mNotice = MutableStateFlow<ExportNotice?>(null)
    override val notice: StateFlow<ExportNotice?> = mNotice

    override fun dismissNotice() {
        mNotice.value = null
    }

    override suspend fun share(image: ExportImage): SharedImage? = when (val result = load(image, SaveFormat.STORED)) {
        is StoredImageResult.Failed -> null.also { mNotice.value = ExportNotice.NotShared(result.failure.toExport()) }
        is StoredImageResult.Ready -> try {
            SharedImage(copies.add(result.path, image.fileName(result.path)), result.path.mimeType())
        } catch (e: IOException) {
            Reporter.warn("an image could not be copied for another app", where = logTag, exception = e)
            null.also { mNotice.value = ExportNotice.NotShared(ExportFailure.Phone) }
        }
    }

    override fun save(image: ExportImage, format: SaveFormat) {
        scope.launch {
            val saving = launch {
                delay(A_MOMENT)
                mNotice.value = ExportNotice.Saving
            }
            val result = saved(image, format)
            saving.cancel()
            mNotice.value = result
        }
    }

    private suspend fun saved(image: ExportImage, format: SaveFormat): ExportNotice {
        val path = when (val result = load(image, format)) {
            is StoredImageResult.Failed -> return ExportNotice.NotSaved(result.failure.toExport())
            is StoredImageResult.Ready -> result.path
        }
        val isSaved = gallery.save(path, image.fileName(path), path.mimeType())
        if (format != SaveFormat.STORED) withContext(dispatchers.io) { SystemFileSystem.delete(path, mustExist = false) }
        return if (isSaved) ExportNotice.Saved else ExportNotice.NotSaved(ExportFailure.Phone)
    }

    private suspend fun load(image: ExportImage, format: SaveFormat): StoredImageResult {
        val owner = session.source.first()?.owner ?: return StoredImageResult.Failed(ListFailure.SessionExpired)
        val result = when (format) {
            SaveFormat.STORED -> stored.get(owner, image.id, image.file)
            SaveFormat.JPEG -> stored.convert(owner, image.id, ImageConversion.JPEG)
            SaveFormat.PNG -> stored.convert(owner, image.id, ImageConversion.PNG)
        }
        if (result == StoredImageResult.Failed(ListFailure.Gone)) changes.onGone(image.id)
        return result
    }

    private companion object {
        val A_MOMENT = 1.seconds
    }
}

private fun ListFailure.toExport() = when (this) {
    ListFailure.Gone -> ExportFailure.Gone
    ListFailure.NotAllowed -> ExportFailure.NotAllowed
    ListFailure.SessionExpired -> ExportFailure.SignedOut
    ListFailure.Unavailable, ListFailure.SectionGone -> ExportFailure.NoConnection
}

/** Files on the phone end in the server's name of their format. */
private val Path.format get() = name.substringAfterLast('.')

private fun Path.mimeType() = "image/$format"

private fun ExportImage.fileName(path: Path) = "$name.${if (path.format == "jpeg") "jpg" else path.format}"
