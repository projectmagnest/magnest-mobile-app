package io.projectmagnest.editing

import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.content.RunningCompression
import io.projectmagnest.content.CompressActions
import io.projectmagnest.content.CompressionEstimate
import io.projectmagnest.content.CompressionSettings
import io.projectmagnest.content.EstimateResult
import io.projectmagnest.content.ListFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CompressAskingTest {

    private var answer = CompletableDeferred<EstimateResult>()
    private val asked = mutableListOf<List<String>>()
    private val actions = object : CompressActions {
        override val running = MutableStateFlow<RunningCompression?>(null)
        override suspend fun compressImages(
            ids: List<String>,
            originals: Int,
            onProgress: (Int) -> Unit,
        ) = error("only the ViewModel does that")
        override suspend fun estimateCompression(ids: List<String>): EstimateResult {
            asked += ids
            return answer.await()
        }
        override suspend fun compressImage(id: String) = error("only the ViewModel does that")
    }
    private val asking = CompressAsking(CoroutineScope(Dispatchers.Unconfined), actions)

    private fun estimate(toCompress: Int) = CompressionEstimate(toCompress, 0, 0, 5, 0, CompressionSettings(1024, 95))

    @Test
    fun `it can be confirmed once and only with the estimate`() {
        asking.ask(listOf("a"))
        assertEquals(CompressQuestion.Checking, asking.question.value)
        assertNull(asking.onConfirmed())

        answer.complete(EstimateResult.Loaded(estimate(1)))
        assertEquals(CompressQuestion.Ready(estimate(1)), asking.question.value)
        assertEquals(listOf("a"), asking.onConfirmed())
        assertNull(asking.onConfirmed())
    }

    @Test
    fun `without an original there is nothing to confirm`() {
        asking.ask(listOf("a"))
        answer.complete(EstimateResult.Loaded(estimate(0)))

        assertNull(asking.onConfirmed())
    }

    @Test
    fun `a failed estimate can be asked for again`() {
        asking.ask(listOf("a"))
        answer.complete(EstimateResult.Failed(ListFailure.Unavailable))
        assertEquals(CompressQuestion.Failed(ListFailure.Unavailable), asking.question.value)

        answer = CompletableDeferred(EstimateResult.Loaded(estimate(1)))
        asking.onRetry()
        assertEquals(CompressQuestion.Ready(estimate(1)), asking.question.value)
        assertEquals(2, asked.size)
    }

    @Test
    fun `an answer after the question was closed does not open it again`() {
        asking.ask(listOf("a"))
        asking.onDismissed()
        answer.complete(EstimateResult.Loaded(estimate(1)))

        assertNull(asking.question.value)
    }
}
