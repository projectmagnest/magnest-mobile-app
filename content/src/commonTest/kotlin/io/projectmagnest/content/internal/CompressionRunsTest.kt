package io.projectmagnest.content.internal

import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.CompressionSummary
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.RunningCompression
import io.projectmagnest.content.ServerContact
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

/** CORE-COMP-4 and MOB-LIB-11. */
@OptIn(ExperimentalCoroutinesApi::class)
class CompressionRunsTest {

    private val server = FakeCompression()
    private val changes = ContentChanges()
    private val session = object : ContentSession {
        override val source = MutableStateFlow<ContentSource?>(ContentSource(SessionOwner("s1", "alex"), "http://home/"))
        override val contact = MutableStateFlow(ServerContact(1))
        override val canEdit = MutableStateFlow(true)
        override val knowsSections = MutableStateFlow(true)
        override fun findServer() = Unit
    }
    private val foreground = object : AppForegroundWatch {
        override val isForeground = MutableStateFlow(true)
    }
    private val summaries = mutableListOf<CompressionSummary>()
    private val outdated = mutableListOf<Set<String>?>()

    /** Like the app: every change of this phone is another contact, which makes it look again. */
    private fun TestScope.runs(): CompressionRuns {
        val runs = CompressionRuns(server, changes, session, foreground, backgroundScope)
        backgroundScope.launch { changes.outdatedFiles.collect { outdated += it } }
        backgroundScope.launch { changes.state.collect { session.contact.value = session.contact.value.copy(times = 1 + it.times) } }
        backgroundScope.launch { runs.follow { summaries += it } }
        runCurrent()
        return runs
    }

    private fun TestScope.pass(seconds: Int) {
        advanceTimeBy(seconds.seconds)
        runCurrent()
    }

    private fun result(compressed: Int, skipped: Int = 0) = CompressionSummary(compressed, skipped, 0, compressed * 10L)
    private fun finished(id: String, compressed: Int) = CompressionRun(id, true, compressed, result(compressed))

    @Test
    fun `a run is followed until it is done and told once`() = runTest {
        val runs = runs()
        assertEquals(StartResult.Started, runs.start(listOf("a", "b", "c")))
        pass(3)
        assertNull(runs.running.value, "nobody has told it to look")
        session.contact.value = ServerContact(5)
        pass(0)
        assertEquals(RunningCompression(0, 3), runs.running.value)

        server.goOn("r1", result(1, skipped = 1))
        pass(3)
        assertEquals(RunningCompression(2, 3), runs.running.value)

        server.goOn("r1", result(2, skipped = 1), isFinished = true)
        pass(3)
        assertNull(runs.running.value)
        assertEquals(listOf(result(2, skipped = 1)), summaries)
        assertEquals(listOf("r1"), server.seen.distinct())
        assertEquals(1, changes.state.value.times)

        val looked = server.looked
        pass(60)
        assertEquals(looked, server.looked, "it does not go on asking")
    }

    @Test
    fun `starting makes it look and several groups have one summary`() = runTest {
        val runs = runs()
        runs.together {
            runs.start(listOf("a"))
            server.goOn("r1", result(1), isFinished = true)
            pass(10)
            assertEquals(emptyList(), summaries, "the others are still on their way")
            runs.start(listOf("b"))
        }
        pass(0)
        assertEquals(RunningCompression(1, 2), runs.running.value)
        server.goOn("r2", result(1), isFinished = true)
        pass(3)

        assertEquals(listOf(result(2)), summaries)
    }

    @Test
    fun `what ended while the app was closed is told at the next start`() = runTest {
        server.runs = listOf(finished("y", 6), finished("x", 12))
        runs()

        assertEquals(listOf(result(18)), summaries)
        assertEquals(setOf("x", "y"), server.seen.toSet())
        assertEquals(listOf<Set<String>?>(null), outdated, "nobody knows which images these were")
    }

    @Test
    fun `the files of images that are compressed are outdated from the start and once more at the end`() = runTest {
        val runs = runs()
        runs.together { runs.start(listOf("a", "b")) }
        pass(0)
        server.goOn("r1", result(2), isFinished = true)
        pass(3)

        assertEquals(listOf<Set<String>?>(setOf("a", "b"), setOf("a", "b")), outdated)
    }

    @Test
    fun `a summary that the web app has shown is not shown again`() = runTest {
        server.runs = listOf(CompressionRun("web", false, 4, result(1)))
        val runs = runs()
        assertEquals(RunningCompression(1, 4), runs.running.value)

        server.runs = emptyList()
        pass(3)
        assertNull(runs.running.value)
        assertEquals(emptyList(), summaries)
        assertEquals(1, changes.state.value.times, "but everything is loaded again")
    }

    @Test
    fun `a lost note that it was seen is sent again and the summary is not shown twice`() = runTest {
        server.runs = listOf(finished("x", 1))
        server.losesSeen = true
        runs()
        server.losesSeen = false
        session.contact.value = ServerContact(9)
        pass(0)

        assertEquals(1, summaries.size)
        assertEquals(emptyList(), server.runs)
    }

    @Test
    fun `it does not ask in the background or without a connection`() = runTest {
        server.runs = listOf(CompressionRun("x", false, 4, result(1)))
        val runs = runs()
        foreground.isForeground.value = false
        pass(0)
        val looked = server.looked
        pass(60)
        assertEquals(looked, server.looked)

        foreground.isForeground.value = true
        pass(0)
        assertEquals(RunningCompression(1, 4), runs.running.value)
        session.contact.value = ServerContact(1, isLost = true)
        pass(0)
        assertNull(runs.running.value)
    }

    @Test
    fun `one lost answer while a run is going does not end the following`() = runTest {
        server.runs = listOf(CompressionRun("x", false, 4, result(1)))
        val runs = runs()
        server.canRead = false
        pass(3)
        assertEquals(RunningCompression(1, 4), runs.running.value)
        server.canRead = true
        server.goOn("x", result(4), isFinished = true)
        pass(3)
        assertEquals(1, summaries.size)
    }

    @Test
    fun `after a lost answer the new run is looked for before it is started again`() = runTest {
        val runs = runs()
        server.lostStarts = 1
        server.startsAnyway = true
        assertEquals(StartResult.Started, runs.start(listOf("a", "b")))
        assertEquals(listOf(2), server.started)

        server.lostStarts = 1
        server.startsAnyway = false
        assertEquals(StartResult.Started, runs.start(listOf("c")))
        assertEquals(listOf(2, 1, 1), server.started)

        server.lostStarts = 2
        assertEquals(StartResult.Failed(EditFailure(ListFailure.Unavailable)), runs.start(listOf("d")))
    }

    @Test
    fun `without an answer it is not known and found out later`() = runTest {
        val runs = runs()
        server.runs = listOf(CompressionRun("old", false, 1, result(0)))
        val ids = listOf("a", "b")
        val before = setOf("old")
        assertEquals(false, runs.isStarted(ids, before))

        server.runs = listOf(CompressionRun("new", false, 2, result(0))) + server.runs
        assertEquals(true, runs.isStarted(ids, before))
        server.canRead = false
        assertNull(runs.isStarted(ids, before))
    }

    @Test
    fun `another user hears nothing of it`() = runTest {
        server.runs = listOf(CompressionRun("x", false, 4, result(1)))
        val runs = runs()
        server.runs = emptyList()
        session.source.value = ContentSource(SessionOwner("s1", "kim"), "http://home/")
        pass(3)

        assertNull(runs.running.value)
        assertEquals(0, changes.state.value.times)
    }
}
