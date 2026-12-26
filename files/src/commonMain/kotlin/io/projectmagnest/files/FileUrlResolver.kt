package io.projectmagnest.files

import dev.zacsweers.metro.Inject
import io.projectmagnest.libcommon.text.UrlEncoder
import io.projectmagnest.network.server.ServerProvider

/**
 * Builds absolute URLs for server-stored files from the bare file name an API returns (`"u42-mini.jpg"`). Domain code exposes these
 * URLs; screens hand them to the composables of `:images`.
 *
 * Resolve late, when the state for the screen is built, and never store the result: it holds the address of the server that is
 * current now, and the user may switch it (KMP-04).
 */
@Inject
class FileUrlResolver(private val config: FilesConfig, private val servers: ServerProvider) {

    /**
     * Absolute URL for [fileName], for instance `https://host/v1/files/u42-mini.jpg`. `null` for a null or blank name and while no
     * server is chosen, so the UI shows its placeholder without a request. `/` in the name separates folders.
     */
    fun fileUrl(fileName: String?): String? {
        val name = fileName?.trim('/')?.takeIf { it.isNotBlank() } ?: return null
        return serverUrl(config.filesPath.trim('/') + "/" + name)
    }

    /** Absolute URL for files that lie elsewhere on the server than the others. @param path from the server's root. */
    fun serverUrl(path: String): String? {
        val server = servers.current.value ?: return null
        return config.baseUrl(server).trimEnd('/') + "/" + path.split('/').joinToString("/", transform = UrlEncoder::encode)
    }
}
