package io.projectmagnest.content.internal

import kotlin.time.Duration.Companion.minutes
import io.ktor.client.request.parameter
import io.ktor.client.plugins.timeout
import io.projectmagnest.content.ImageConversion
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import io.projectmagnest.content.ListFailure
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.network.HttpStatus
import io.projectmagnest.network.ServerHttpClientFactory
import io.projectmagnest.network.apiErrorCode
import io.projectmagnest.network.endpoint
import io.projectmagnest.network.sendTo
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.serialization.json.Json

/** Loads the stored file of an image. Blocks while it writes. */
interface StoredImageLoader {
    /** Returns why it failed, `null` when the whole file is in [target]. @param to `null` for the file as it is stored. */
    suspend fun load(serverId: String, imageId: String, target: Path, to: ImageConversion? = null): ListFailure?
}

/**
 * `GET /api/v1/items/{id}/file`, or `…/download?format=jpeg` for a converted one. A client of its own, so that no image is read into memory for the log; like every client of the factory it
 * sends the token to the current server only, after that has proved who it is.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class HttpStoredImageLoader internal constructor(
    clients: ServerHttpClientFactory,
    private val servers: ServerProvider,
    private val json: Json,
) : StoredImageLoader {

    private val http = clients.create(where = "Http-Files")

    override suspend fun load(serverId: String, imageId: String, target: Path, to: ImageConversion?): ListFailure? {
        val server = servers.current.value?.takeIf { it.id == serverId } ?: return ListFailure.Unavailable
        return http.loadFile(server, imageId, target, json, to)
    }
}

internal suspend fun HttpClient.loadFile(
    server: Server,
    imageId: String,
    target: Path,
    json: Json,
    to: ImageConversion? = null,
): ListFailure? = try {
    prepareGet {
        sendTo(server)
        if (to == null) {
            endpoint("api", "v1", "items", imageId, "file")
        } else {
            endpoint("api", "v1", "items", imageId, "download")
            parameter("format", to.format)
            // The server says nothing until the whole image is converted.
            timeout { socketTimeoutMillis = CONVERSION.inWholeMilliseconds }
        }
    }.execute { response ->
        if (response.status.isSuccess()) {
            response.writeTo(target)
            null
        } else {
            response.failure(json)
        }
    }
} catch (e: CancellationException) {
    // Ktor may report a timeout as a cancellation. If the caller itself is alive, the request failed.
    currentCoroutineContext().ensureActive()
    if (e.cause is IOException) ListFailure.Unavailable else throw e
} catch (_: IOException) {
    ListFailure.Unavailable
}

private suspend fun HttpResponse.writeTo(target: Path) {
    val channel = bodyAsChannel()
    val piece = ByteArray(PIECE_BYTES)
    var written = 0L
    SystemFileSystem.sink(target).buffered().use { sink ->
        while (true) {
            val count = channel.readAvailable(piece)
            if (count < 0) break
            sink.write(piece, 0, count)
            written += count
        }
    }
    val expected = contentLength()
    if (expected != null && expected != written) throw IOException("the file ended early")
}

private suspend fun HttpResponse.failure(json: Json): ListFailure {
    if (status.value == HttpStatus.UNAUTHORIZED) return ListFailure.SessionExpired
    return when (val code = apiErrorCode(json)) {
        ITEM_NOT_FOUND -> ListFailure.Gone
        SCOPE_MISSING -> ListFailure.NotAllowed
        else -> ListFailure.Unavailable.also { Reporter.error("GET a file → ${status.value} $code", where = "StoredImages") }
    }
}

private const val PIECE_BYTES = 64 * 1024
private val CONVERSION = 2.minutes
