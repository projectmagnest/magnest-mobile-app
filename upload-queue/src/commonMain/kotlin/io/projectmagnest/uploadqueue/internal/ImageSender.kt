package io.projectmagnest.uploadqueue.internal

import io.projectmagnest.uploadqueue.UploadTarget
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.timeout
import io.ktor.client.request.accept
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.OutgoingContent
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import io.projectmagnest.apiclient.models.ImageUploadResult
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.network.ApiObserver
import io.projectmagnest.network.HttpStatus
import io.projectmagnest.network.ServerHttpClientFactory
import io.projectmagnest.network.apiErrorCode
import io.projectmagnest.network.decode
import io.projectmagnest.network.endpoint
import io.projectmagnest.network.sendTo
import io.projectmagnest.network.server.Server
import io.projectmagnest.uploadqueue.SaveQuality
import io.projectmagnest.uploadqueue.UploadProblem
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

sealed interface SendResult {
    data class Saved(val itemId: String) : SendResult
    data class Duplicate(val itemId: String, val collectionId: String? = null) : SendResult

    /** The collection was deleted. The same image may be sent again without one. */
    data object CollectionGone : SendResult

    /** Only the section was deleted. Nothing was saved, and the same image may be sent again without it. */
    data object SectionGone : SendResult
    data class Refused(val problem: UploadProblem) : SendResult

    /** No answer, or none about the image. @param after the server said when to come back. */
    data class NotNow(val after: Duration? = null) : SendResult
}

/** Sends one image. */
interface ImageSender {
    /** Main-safe. Cancelling it ends the request. @param onProgress the percent that was sent; called from any thread. */
    suspend fun send(server: Server, upload: Upload, onProgress: (Int) -> Unit): SendResult
}

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class HttpImageSender internal constructor(
    clients: ServerHttpClientFactory,
    observers: Set<ApiObserver>,
    private val json: Json,
    private val dispatchers: DispatcherProvider,
) : ImageSender {

    private val http = clients.create(where = "Http-Upload", logLevel = LogLevel.HEADERS, observers = observers)

    override suspend fun send(server: Server, upload: Upload, onProgress: (Int) -> Unit): SendResult = withContext(dispatchers.io) {
        http.sendImage(server, upload, json, onProgress)
    }
}

internal suspend fun HttpClient.sendImage(server: Server, upload: Upload, json: Json, onProgress: (Int) -> Unit): SendResult = try {
    val response = post {
        sendTo(server)
        endpoint("api", "v1", "images")
        parameter("mode", if (upload.quality == SaveQuality.ORIGINAL) "original" else "compressed")
        upload.target.collectionId?.let { parameter("collectionId", it) }
        upload.target.sectionId?.let { parameter("sectionId", it) }
        if (upload.savesDuplicate) parameter("duplicates", "save")
        upload.name?.let { parameter("fileName", it.take(MAX_NAME_LENGTH)) }
        upload.screenshot?.let { screenshot ->
            parameter("screenshot", true)
            screenshot.app?.let { parameter("screenshotApp", it) }
        }
        header("Idempotency-Key", upload.key)
        accept(ContentType.Application.Json)
        accept(ContentType.Application.ProblemJson)
        // After the last byte the server unpacks and compresses the image, and says nothing meanwhile.
        timeout { socketTimeoutMillis = SILENCE.inWholeMilliseconds }
        setBody(FileContent(upload.file, onProgress))
    }
    response.toResult(json, upload.target)
} catch (e: CancellationException) {
    // Ktor may report a timeout as a cancellation. If the caller itself is alive, the request failed.
    currentCoroutineContext().ensureActive()
    if (e.cause is IOException) SendResult.NotNow() else throw e
} catch (_: IOException) {
    SendResult.NotNow()
} catch (_: SerializationException) {
    // A success without a usable body: a proxy, or a hotel's login page. The key makes the next try harmless.
    SendResult.NotNow()
}

private suspend fun HttpResponse.toResult(json: Json, target: UploadTarget): SendResult {
    if (status.isSuccess()) {
        val result = decode<ImageUploadResult>(json)
        val item = result.item
        val duplicate = result.duplicateOf
        return when {
            item != null -> SendResult.Saved(item.id)
            duplicate != null -> SendResult.Duplicate(duplicate.itemId, duplicate.collectionId)
            else -> SendResult.NotNow()
        }
    }
    val code = apiErrorCode(json)
    val problem = PROBLEMS[code]
    return when {
        problem != null -> SendResult.Refused(problem)
        code == "content.collection-not-found" && target.collectionId != null -> SendResult.CollectionGone
        code == "content.section-not-found" && target.sectionId != null -> SendResult.SectionGone
        code == "content.upload-in-progress" -> SendResult.NotNow(headers[HttpHeaders.RetryAfter]?.toLongOrNull()?.seconds)
        // A proxy in front of the server has a limit of its own.
        status.value == PAYLOAD_TOO_LARGE -> SendResult.Refused(UploadProblem.TOO_LARGE)
        // Without a code, the answer is not from the server. A 401 is the end of the session, which `:auth` notices.
        code == null || status.value == HttpStatus.UNAUTHORIZED || status.value == HttpStatus.TOO_MANY_REQUESTS ||
            status.value >= HttpStatus.SERVER_ERROR -> SendResult.NotNow(headers[HttpHeaders.RetryAfter]?.toLongOrNull()?.seconds)
        else -> SendResult.Refused(UploadProblem.REFUSED)
    }
}

/** Reads the file in pieces while it is sent, again from the start for every try. */
private class FileContent(private val file: Path, private val onProgress: (Int) -> Unit) : OutgoingContent.WriteChannelContent() {

    override val contentType = ContentType.Application.OctetStream
    override val contentLength = SystemFileSystem.metadataOrNull(file)?.size ?: throw IOException("the image is gone")

    override suspend fun writeTo(channel: ByteWriteChannel) = SystemFileSystem.source(file).buffered().use { source ->
        val piece = ByteArray(PIECE_BYTES)
        var sent = 0L
        while (true) {
            val count = source.readAtMostTo(piece)
            if (count < 0) break
            channel.writeFully(piece, 0, count)
            sent += count
            onProgress((sent * 100 / contentLength.coerceAtLeast(1)).toInt())
        }
    }
}

private val PROBLEMS = mapOf(
    "storage.image-unsupported" to UploadProblem.NOT_SUPPORTED,
    "storage.image-heic" to UploadProblem.NOT_SUPPORTED,
    "storage.image-too-large" to UploadProblem.TOO_LARGE,
    "storage.image-too-many-pixels" to UploadProblem.TOO_MANY_PIXELS,
    "storage.image-unreadable" to UploadProblem.UNREADABLE,
    "storage.disk-full" to UploadProblem.DISK_FULL,
)
private const val PAYLOAD_TOO_LARGE = 413
private const val MAX_NAME_LENGTH = 255
private const val PIECE_BYTES = 64 * 1024
private val SILENCE = 90.seconds
