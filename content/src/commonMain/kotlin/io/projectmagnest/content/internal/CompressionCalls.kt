package io.projectmagnest.content.internal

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

    private companion object {
        val COMPRESSING = 2.minutes
    }
}

internal fun EstimateDto.toDomain() = CompressionEstimate(
    toCompress = toCompress,
    alreadyCompressed = alreadyCompressed,
    animated = animated,
    freedBytes = estimatedFreedBytes,
    sharedFiles = sharedFiles,
    settings = CompressionSettings(compression.maxSide, compression.quality),
)
