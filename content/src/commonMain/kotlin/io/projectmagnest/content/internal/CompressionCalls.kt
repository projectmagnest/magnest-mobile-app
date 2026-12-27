package io.projectmagnest.content.internal

import io.projectmagnest.apiclient.models.CompressionRunList
import io.projectmagnest.apiclient.models.CompressionRun as RunDto
import io.projectmagnest.content.CompressionSummary
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.client.plugins.timeout
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.projectmagnest.apiclient.models.CompressionResult
import io.projectmagnest.apiclient.models.ItemIds
import io.projectmagnest.content.CompressionEstimate
import io.projectmagnest.content.CompressionSettings
import io.projectmagnest.network.ApiClient
import io.projectmagnest.network.decode
import io.projectmagnest.network.endpoint
import kotlin.time.Duration.Companion.minutes
import io.projectmagnest.apiclient.models.CompressionEstimate as EstimateDto

/** The requests about compressing, one function each and no decisions: those are made by [Compressor]. */
interface CompressionCalls {
    suspend fun estimate(ids: List<String>): EditAnswer<CompressionEstimate>

    /** Answers how many bytes were freed; 0 while the file is still in use. */
    suspend fun compress(id: String): EditAnswer<Long>

    /** The server ignores what is no original. */
    suspend fun startRun(ids: List<String>): EditAnswer<CompressionRun>

    /** Those that are going, and those whose summary nobody has seen: at most 20, the newest first. */
    suspend fun runs(): EditAnswer<List<CompressionRun>>
    suspend fun markSeen(runId: String): EditAnswer<Unit>
}

data class CompressionRun(val id: String, val isFinished: Boolean, val total: Int, val result: CompressionSummary) {
    val done: Int get() = result.compressed + result.skipped + result.failed
}

/** Refusals: see [toEditAnswer]. */
@Inject
@ContributesBinding(AppScope::class)
class ApiCompressionCalls internal constructor(private val api: ApiClient) : CompressionCalls {

    override suspend fun estimate(ids: List<String>) = api.call(
        request = {
            method = HttpMethod.Post
            endpoint("api", "v1", "items", "compression-estimate")
            contentType(ContentType.Application.Json)
            setBody(ItemIds(ids))
        },
        onFailure = { EditAnswer.Lost },
    ) { answer -> answer.toEditAnswer(api.json) { it.decode<EstimateDto>(api.json).toDomain() } }

    override suspend fun compress(id: String) = api.call(
        request = {
            method = HttpMethod.Post
            endpoint("api", "v1", "items", id, "compression")
            // The server answers when it is done, and a large image waits for its turn.
            timeout { socketTimeoutMillis = COMPRESSING.inWholeMilliseconds }
        },
        onFailure = { EditAnswer.Lost },
    ) { answer -> answer.toEditAnswer(api.json) { it.decode<CompressionResult>(api.json).freedBytes } }

    override suspend fun startRun(ids: List<String>) = api.call(
        request = {
            method = HttpMethod.Post
            endpoint("api", "v1", "compression-runs")
            contentType(ContentType.Application.Json)
            setBody(ItemIds(ids))
        },
        onFailure = { EditAnswer.Lost },
    ) { answer -> answer.toEditAnswer(api.json) { it.decode<RunDto>(api.json).toDomain() } }

    override suspend fun runs() = api.call(
        request = {
            method = HttpMethod.Get
            endpoint("api", "v1", "compression-runs")
        },
        onFailure = { EditAnswer.Lost },
    ) { answer -> answer.toEditAnswer(api.json) { body -> body.decode<CompressionRunList>(api.json).items.map { it.toDomain() } } }

    override suspend fun markSeen(runId: String) = api.call(
        request = {
            method = HttpMethod.Post
            endpoint("api", "v1", "compression-runs", runId, "seen")
        },
        onFailure = { EditAnswer.Lost },
    ) { answer -> answer.toEditAnswer(api.json) { } }

    private companion object {
        val COMPRESSING = 2.minutes
    }
}

internal fun RunDto.toDomain() = CompressionRun(
    id = id,
    isFinished = state == RunDto.State.FINISHED,
    total = total,
    result = CompressionSummary(compressed, skipped, failed, freedBytes),
)

internal fun EstimateDto.toDomain() = CompressionEstimate(
    toCompress = toCompress,
    alreadyCompressed = alreadyCompressed,
    animated = animated,
    freedBytes = estimatedFreedBytes,
    sharedFiles = sharedFiles,
    settings = CompressionSettings(compression.maxSide, compression.quality),
)
