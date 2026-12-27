package io.projectmagnest.content.internal

import dev.zacsweers.metro.Inject
import io.projectmagnest.content.CompressionEstimate
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.EstimateResult
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageDetailsSource
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NotCompressed
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

sealed interface CompressOutcome {
    /** @param freedBytes `null` when the answer that said it was lost. */
    data class Done(val freedBytes: Long?) : CompressOutcome
    data class Left(val reason: NotCompressed) : CompressOutcome
    data class Failed(val reason: EditFailure) : CompressOutcome
}

/** Compresses images and tells [ContentChanges] once that is certain (PRJ-DATA-05). */
@Inject
class Compressor internal constructor(
    private val calls: CompressionCalls,
    private val images: ImageDetailsSource,
    private val changes: ContentChanges,
) {
    suspend fun estimate(ids: List<String>): EstimateResult {
        var sum: CompressionEstimate? = null
        for (group in ids.chunked(EditActions.IMAGES_AT_ONCE)) {
            val part = when (val answer = calls.estimate(group)) {
                is EditAnswer.Done -> answer.value
                is EditAnswer.Refused -> return EstimateResult.Failed(answer.failure)
                EditAnswer.Lost -> return EstimateResult.Failed(ListFailure.Unavailable)
            }
            sum = sum?.plus(part) ?: part
        }
        return sum?.let(EstimateResult::Loaded) ?: EstimateResult.Failed(ListFailure.Unavailable)
    }

    private operator fun CompressionEstimate.plus(other: CompressionEstimate) = CompressionEstimate(
        toCompress + other.toCompress,
        alreadyCompressed + other.alreadyCompressed,
        animated + other.animated,
        freedBytes + other.freedBytes,
        sharedFiles + other.sharedFiles,
        other.settings,
    )

    suspend fun compress(id: String): CompressOutcome = when (val answer = calls.compress(id)) {
        is EditAnswer.Done -> CompressOutcome.Done(answer.value).also { onCompressed(id) }
        is EditAnswer.Refused -> refused(id, answer)
        EditAnswer.Lost -> look(id)
    }

    /** It is compressed: found out later, or done by somebody else. */
    fun onCompressed(id: String) = changes.onCompressed(listOf(id))

    private fun refused(id: String, answer: EditAnswer.Refused): CompressOutcome = when (answer.code) {
        // The server now counts it as "Keep original".
        NOT_SMALLER -> CompressOutcome.Left(NotCompressed.NotSmaller).also { changes.onChanged() }
        ANIMATED -> CompressOutcome.Left(NotCompressed.Animated)
        ALREADY_COMPRESSED -> CompressOutcome.Left(NotCompressed.AlreadyCompressed).also { onCompressed(id) }
        else -> CompressOutcome.Failed(EditFailure(answer.failure))
    }

    /** A proxy may have given up while the server goes on: it gets a little more time. */
    private suspend fun look(id: String): CompressOutcome {
        repeat(LOOKS) { time ->
            if (time > 0) delay(LOOK_AGAIN)
            when (isCompressed(id)) {
                true -> return CompressOutcome.Done(freedBytes = null).also { onCompressed(id) }
                false -> Unit
                null -> return CompressOutcome.Failed(EditFailure(ListFailure.Unavailable, isKnown = false))
            }
        }
        return CompressOutcome.Failed(EditFailure(ListFailure.Unavailable))
    }

    /** `null` when the server cannot be asked. */
    suspend fun isCompressed(id: String): Boolean? = when (val result = images.details(id, grid = null)) {
        is ImageDetailsResult.Loaded -> result.details.isCompressed
        is ImageDetailsResult.Failed -> if (result.failure == ListFailure.Gone) false else null
    }

    private companion object {
        const val LOOKS = 6
        val LOOK_AGAIN = 3.seconds
        const val NOT_SMALLER = "content.compression-not-smaller"
        const val ANIMATED = "content.image-animated"
        const val ALREADY_COMPRESSED = "content.image-already-compressed"
    }
}
