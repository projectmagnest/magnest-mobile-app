package io.projectmagnest.item.domain.export

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.Images.Media
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import io.projectmagnest.content.di.ContentScope
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import java.io.File
import java.io.IOException

/**
 * MediaStore, which needs no permission for the app's own pictures. While a file is written it is "pending": no other app sees it. What an app
 * that was closed in the middle left behind is deleted at the next start.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<PhoneGallery>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class MediaStoreGallery internal constructor(
    private val context: Context,
    private val dispatchers: DispatcherProvider,
    @param:ContentScope private val scope: CoroutineScope,
) : PhoneGallery, StartupTask {

    private val logTag = logTag()
    private val resolver: ContentResolver get() = context.contentResolver
    private val pictures: Uri get() = Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /** One after another, and never while the leftovers are deleted: a file that is being written looks the same. */
    private val guard = Mutex()

    override fun start() {
        scope.launch {
            guard.withLock { withContext(dispatchers.io) { attempt("leftovers in the gallery could not be deleted") { deletePending() } } }
        }
    }

    override suspend fun save(file: Path, fileName: String, mimeType: String): Boolean = guard.withLock {
        withContext(dispatchers.io) {
            attempt("an image could not be saved to the gallery") { write(File(file.toString()), fileName, mimeType) } != null
        }
    }

    private fun write(file: File, fileName: String, mimeType: String) {
        val values = ContentValues().apply {
            put(Media.DISPLAY_NAME, fileName)
            put(Media.MIME_TYPE, mimeType)
            put(Media.RELATIVE_PATH, FOLDER)
            put(Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(pictures, values) ?: throw IOException("no entry in the gallery")
        var isDone = false
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("the entry cannot be written")
            output.use { target -> file.inputStream().use { it.copyTo(target) } }
            if (resolver.update(uri, ContentValues().apply { put(Media.IS_PENDING, 0) }, null, null) ==
                0
            ) {
                throw IOException("the entry is gone")
            }
            isDone = true
        } finally {
            if (!isDone) attempt("half an image stays invisible in the gallery until the next start") { resolver.delete(uri, null, null) }
        }
    }

    private fun deletePending() {
        val selection = "${Media.IS_PENDING} = 1 AND ${Media.OWNER_PACKAGE_NAME} = ? AND ${Media.RELATIVE_PATH} = ?"
        val arguments = arrayOf(context.packageName, "$FOLDER/")
        val columns = arrayOf(Media._ID)
        val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val query = Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arguments)
                putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
            }
            resolver.query(pictures, columns, query, null)
        } else {
            @Suppress("DEPRECATION") // The only way on Android 10.
            resolver.query(MediaStore.setIncludePending(pictures), columns, selection, arguments, null)
        }
        val ids = cursor?.use { rows -> buildList { while (rows.moveToNext()) add(rows.getLong(0)) } }.orEmpty()
        ids.forEach { resolver.delete(Uri.withAppendedPath(pictures, "$it"), null, null) }
    }

    /** The gallery is another app: it answers with all kinds of exceptions. */
    private fun <T> attempt(problem: String, block: () -> T): T? = try {
        block()
    } catch (e: IOException) {
        null.also { Reporter.warn(problem, where = logTag, exception = e) }
    } catch (e: SecurityException) {
        null.also { Reporter.warn(problem, where = logTag, exception = e) }
    } catch (e: IllegalArgumentException) {
        null.also { Reporter.warn(problem, where = logTag, exception = e) }
    } catch (e: IllegalStateException) {
        null.also { Reporter.warn(problem, where = logTag, exception = e) }
    } catch (e: SQLiteException) {
        null.also { Reporter.warn(problem, where = logTag, exception = e) }
    }

    private companion object {
        val FOLDER = "${Environment.DIRECTORY_PICTURES}/Magnest"
    }
}
