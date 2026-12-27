package io.projectmagnest.content.internal

import io.projectmagnest.content.CompressionSummary
import io.projectmagnest.content.CompressionEstimate
import io.projectmagnest.content.CompressionSettings
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.EstimateResult
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageDetailsSource
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NotCompressed
import io.projectmagnest.content.ServerImage
import io.projectmagnest.content.StoredFile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** MOB-LIB-11 and CORE-COMP-3. */
@OptIn(ExperimentalCoroutinesApi::class)
class CompressorTest {

    private val server = FakeCompression()
    private val changes = ContentChanges()
    private val compressor = Compressor(server, server, changes)
    private val now get() = changes.state.value

    @Test
    fun `what is compressed is told with the space it freed`() = runTest {
        assertEquals(CompressOutcome.Done(2_900_000), compressor.compress("a"))

        assertEquals(setOf("a"), now.compressed)
        assertEquals(1, now.times)
    }

    @Test
    fun `the server's reasons are told apart`() = runTest {
        suspend fun refused(code: String, failure: ListFailure = ListFailure.Unavailable): CompressOutcome {
            server.answer = EditAnswer.Refused(failure, code)
            return compressor.compress("a")
        }
        assertEquals(CompressOutcome.Left(NotCompressed.NotSmaller), refused("content.compression-not-smaller"))
        assertEquals(CompressOutcome.Left(NotCompressed.Animated), refused("content.image-animated"))
        assertEquals(emptySet(), now.compressed)
        assertEquals(CompressOutcome.Failed(EditFailure(ListFailure.Unavailable)), refused("storage.image-unreadable"))
        assertEquals(CompressOutcome.Failed(EditFailure(ListFailure.Gone)), refused("content.item-not-found", ListFailure.Gone))

        // Somebody else did it: the original on the phone is outdated too.
        assertEquals(CompressOutcome.Left(NotCompressed.AlreadyCompressed), refused("content.image-already-compressed"))
        assertEquals(setOf("a"), now.compressed)
    }

    @Test
    fun `after a lost answer it looks how the image is stored and never sends it again`() = runTest {
        server.answer = EditAnswer.Lost
        server.isCompressed = true
        assertEquals(CompressOutcome.Done(freedBytes = null), compressor.compress("a"))
        assertEquals(1, server.requests)
    }

    @Test
    fun `a server that is still busy gets a little time`() = runTest {
        server.answer = EditAnswer.Lost
        server.compressedAfterLooks = 3
        assertEquals(CompressOutcome.Done(freedBytes = null), compressor.compress("a"))
        assertEquals(6_000, currentTime)

        server.isCompressed = false
        server.compressedAfterLooks = null
        assertEquals(CompressOutcome.Failed(EditFailure(ListFailure.Unavailable)), compressor.compress("a"))
        assertEquals(2, server.requests)
    }

    @Test
    fun `without an answer nothing is claimed`() = runTest {
        server.answer = EditAnswer.Lost
        server.canRead = false

        assertEquals(CompressOutcome.Failed(EditFailure(ListFailure.Unavailable, isKnown = false)), compressor.compress("a"))
        assertEquals(emptySet(), now.compressed)
    }

    @Test
    fun `an estimate of many images is added up in groups`() = runTest {
        val ids = List(1200) { "i$it" }

        val estimate = (compressor.estimate(ids) as EstimateResult.Loaded).estimate

        assertEquals(listOf(500, 500, 200), server.estimated)
        assertEquals(CompressionEstimate(1200, 3, 3, 1200, 3, CompressionSettings(1024, 95)), estimate)
    }

    @Test
    fun `an estimate that is incomplete is none`() = runTest {
        server.estimateFailsFrom = 1
        assertEquals(EstimateResult.Failed(ListFailure.NotAllowed), compressor.estimate(List(501) { "i$it" }))
    }
}

/** Compresses one image; an estimate says one of each kind per request and frees a byte per image. */
internal class FakeCompression : CompressionCalls, ImageDetailsSource {
    var answer: EditAnswer<Long> = EditAnswer.Done(2_900_000)
    var isCompressed = false
    var compressedAfterLooks: Int? = null
    var canRead = true
    var requests = 0
    private var looks = 0
    val estimated = mutableListOf<Int>()
    var estimateFailsFrom = Int.MAX_VALUE

    override suspend fun compress(id: String): EditAnswer<Long> {
        requests++
        if (answer is EditAnswer.Done) isCompressed = true
        return answer
    }

    /** The server's runs, the newest first; the test lets them go on. */
    var runs = emptyList<CompressionRun>()
    val seen = mutableListOf<String>()
    val started = mutableListOf<Int>()
    var looked = 0

    /** Answers to starting that get lost, after the server did it or not. */
    var lostStarts = 0
    var startsAnyway = false
    var losesSeen = false

    override suspend fun startRun(ids: List<String>): EditAnswer<CompressionRun> {
        started += ids.size
        val isLost = lostStarts-- > 0
        val run = CompressionRun("r${started.size}", false, ids.size, CompressionSummary(0, 0, 0, 0))
        if (!isLost || startsAnyway) runs = listOf(run) + runs
        return if (isLost) EditAnswer.Lost else EditAnswer.Done(run)
    }

    override suspend fun runs(): EditAnswer<List<CompressionRun>> {
        looked++
        return if (canRead) EditAnswer.Done(runs) else EditAnswer.Lost
    }

    override suspend fun markSeen(runId: String): EditAnswer<Unit> {
        seen += runId
        if (losesSeen) return EditAnswer.Lost
        runs = runs.filter { it.id != runId }
        return EditAnswer.Done(Unit)
    }

    fun goOn(id: String, result: CompressionSummary, isFinished: Boolean = false) {
        runs = runs.map { if (it.id == id) it.copy(isFinished = isFinished, result = result) else it }
    }

    override suspend fun estimate(ids: List<String>): EditAnswer<CompressionEstimate> {
        if (estimated.size >= estimateFailsFrom) return EditAnswer.Refused(ListFailure.NotAllowed, "auth.scope-missing")
        estimated += ids.size
        return EditAnswer.Done(CompressionEstimate(ids.size, 1, 1, ids.size.toLong(), 1, CompressionSettings(1024, 95)))
    }

    override suspend fun details(id: String, grid: ImageGrid?): ImageDetailsResult {
        if (!canRead) return ImageDetailsResult.Failed(ListFailure.Unavailable)
        looks++
        if (looks == compressedAfterLooks) isCompressed = true
        val image = ServerImage(id, 4, 3, Instant.fromEpochSeconds(0))
        return ImageDetailsResult.Loaded(ImageDetails(image, StoredFile("jpeg", 9), isCompressed = isCompressed))
    }
}
