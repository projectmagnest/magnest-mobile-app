package io.projectmagnest.saving.domain.draft

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.asSource
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag

/**
 * Reads `content://` addresses of **other** apps only. The app can open its own files under any address, so with a `file://` one, or one
 * of its own providers, another app could make it upload what only this app may read.
 */
@Inject
@ContributesBinding(AppScope::class)
class ContentSharedImages internal constructor(private val context: Context) : SharedImages {

    private val logTag = logTag()

    override fun open(address: String): SharedImage? = guarded {
        val uri = Uri.parse(address)
        if (!isForeign(uri)) {
            Reporter.warn("a shared address was refused", where = logTag)
            return null
        }
        val content = context.contentResolver.openInputStream(uri) ?: return null
        SharedImage(guarded { nameOf(uri) }, content.asSource())
    }

    private fun isForeign(uri: Uri): Boolean {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return false
        // `10@authority` is the same provider for another user of the phone.
        val authority = uri.authority?.substringAfterLast('@') ?: return false
        return context.packageManager.resolveContentProvider(authority, 0)?.packageName != context.packageName
    }

    private fun nameOf(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    /** Another app answers here, and it may throw whatever it likes. The address stays out of the log: it can contain a file's name. */
    private inline fun <T> guarded(block: () -> T?): T? = try {
        block()
    } catch (e: Exception) {
        Reporter.debug("a shared image could not be opened: ${e::class.simpleName}", where = logTag)
        null
    }
}
