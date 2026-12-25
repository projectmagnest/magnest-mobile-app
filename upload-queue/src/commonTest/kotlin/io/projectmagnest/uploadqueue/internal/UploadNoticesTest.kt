package io.projectmagnest.uploadqueue.internal

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import io.projectmagnest.uploadqueue.AttentionNotice
import io.projectmagnest.uploadqueue.SendingNotice
import io.projectmagnest.uploadqueue.UploadProblem
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-IMG-13. */
@OptIn(ExperimentalCoroutinesApi::class)
class UploadNoticesTest {

    private val root = Path(SystemTemporaryDirectory, "notices-test-${Random.nextLong()}")

    private fun TestScope.started() = UploadTestEnv(this, root).also {
        it.engine.start()
        it.notices.start()
        runCurrent()
        it.notifier.attention.clear()
        it.notifier.sending.clear()
    }

    private fun TestScope.pass(seconds: Int) {
        advanceTimeBy(seconds * 1000L)
        runCurrent()
    }

    private fun delete(path: Path) {
        if (SystemFileSystem.metadataOrNull(path)?.isDirectory == true) SystemFileSystem.list(path).forEach(::delete)
        SystemFileSystem.delete(path, mustExist = false)
    }

    @AfterTest
    fun cleanUp() = delete(root)

    @Test
    fun `while images are sent one notice counts them and then goes away`() = runTest {
        val env = started()
        val gates = List(3) { CompletableDeferred<Unit>() }
        env.sender.gate = gates[0]
        env.save("a", "b", "c")
        pass(2)
        env.sender.progress(50)
        pass(2)
        assertEquals(SendingNotice(sent = 0, total = 3, percent = 16), env.notifier.sending.last())

        env.sender.gate = gates[1]
        gates[0].complete(Unit)
        pass(2)
        env.sender.gate = gates[2]
        gates[1].complete(Unit)
        pass(2)
        assertEquals(SendingNotice(sent = 2, total = 3, percent = 66), env.notifier.sending.last())

        gates[2].complete(Unit)
        pass(5)
        assertEquals(null, env.notifier.sending.last())
        assertEquals(emptyList(), env.notifier.attention.filterNotNull(), "nobody is told that an image arrived")
    }

    @Test
    fun `a single image that is there at once is not worth a notice`() = runTest {
        val env = started()
        env.save("a")
        pass(5)

        assertEquals(1, env.sender.requests.size)
        assertEquals(emptyList(), env.notifier.sending.filterNotNull())
    }

    @Test
    fun `images that only wait are not announced`() = runTest {
        val env = started()
        env.server.lose()
        env.save("a", "b")
        pass(60)

        assertEquals(emptyList(), env.notifier.sending.filterNotNull())
        assertEquals(emptyList(), env.notifier.attention.filterNotNull())
    }

    @Test
    fun `one notice for the whole batch tells how many need the user`() = runTest {
        val env = started()
        env.sender.answers += listOf(SendResult.Duplicate("x"), SendResult.Saved("y"), SendResult.Duplicate("z"))
        env.save("a", "b", "c")
        pass(5)

        assertEquals(listOf<AttentionNotice?>(AttentionNotice(2, areAllSaved = true)), env.notifier.attention.filterNotNull())
    }

    @Test
    fun `a later failure adds to what the notice says`() = runTest {
        val env = started()
        env.sender.answers += SendResult.Duplicate("x")
        env.save("a")
        pass(5)
        env.sender.answers += SendResult.Refused(UploadProblem.TOO_LARGE)
        env.save("b")
        pass(5)

        assertEquals(AttentionNotice(2, areAllSaved = false), env.notifier.attention.last())
    }

    @Test
    fun `what the user saw in the queue is not announced and the notice goes away`() = runTest {
        val env = started()
        env.sender.answers += SendResult.Duplicate("x")
        env.save("a")
        pass(5)
        env.queue.onShown(true)
        runCurrent()
        assertEquals(null, env.notifier.attention.last())

        env.sender.answers += SendResult.Duplicate("y")
        env.save("b")
        pass(5)
        env.queue.onShown(false)
        pass(5)

        assertEquals(1, env.notifier.attention.filterNotNull().size)
    }

    @Test
    fun `nobody is told twice and not after a restart either`() = runTest {
        val env = started()
        env.sender.answers += SendResult.Duplicate("x")
        env.save("a")
        pass(5)
        assertEquals(1, env.notifier.attention.filterNotNull().size)

        val restarted = started()
        pass(5)
        assertEquals(emptyList(), restarted.notifier.attention)

        restarted.sender.answers += SendResult.Refused(UploadProblem.REFUSED)
        restarted.queue.saveAnyway(restarted.queue.uploads.first().single().id)
        pass(5)
        assertEquals(listOf<AttentionNotice?>(AttentionNotice(1, areAllSaved = false)), restarted.notifier.attention.filterNotNull())
    }

    @Test
    fun `what happened while the phone still asked is told after the answer`() = runTest {
        val env = started()
        env.notifier.isAllowed = false
        env.sender.answers += SendResult.Duplicate("x")
        env.save("a")
        pass(5)

        env.notifier.isAllowed = true
        env.queue.onNotificationsAnswered()
        pass(5)

        assertEquals(listOf<AttentionNotice?>(AttentionNotice(1, areAllSaved = true)), env.notifier.attention)
    }

    @Test
    fun `signing out takes the notice away`() = runTest {
        val env = started()
        env.sender.answers += SendResult.Duplicate("x")
        env.save("a")
        pass(5)

        env.queue.deleteAll()
        runCurrent()

        assertEquals(null, env.notifier.attention.last())
    }
}
