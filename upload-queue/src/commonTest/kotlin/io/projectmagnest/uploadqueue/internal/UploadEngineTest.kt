package io.projectmagnest.uploadqueue.internal

import io.projectmagnest.connectivity.LinkStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readString
import kotlinx.io.writeString
import io.projectmagnest.auth.AuthState
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.uploadqueue.UploadProblem
import io.projectmagnest.uploadqueue.UploadState
import io.projectmagnest.uploadqueue.UploadTarget
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** MOB-IMG-8, 10 and 12, MOB-CONN-9 and 10. */
@OptIn(ExperimentalCoroutinesApi::class)
class UploadEngineTest {

    private val root = Path(SystemTemporaryDirectory, "engine-test-${Random.nextLong()}")

    private fun TestScope.env() = UploadTestEnv(this, root)
    private fun TestScope.started() = env().also {
        it.engine.start()
        runCurrent()
    }

    private suspend fun UploadTestEnv.states() = queue.uploads.first().map { it.state }
    private suspend fun UploadTestEnv.only() = queue.uploads.first().single()
    private val UploadTestEnv.sent get() = sender.requests.map { it.upload.name }

    private fun delete(path: Path) {
        if (SystemFileSystem.metadataOrNull(path)?.isDirectory == true) SystemFileSystem.list(path).forEach(::delete)
        SystemFileSystem.delete(path, mustExist = false)
    }

    @AfterTest
    fun cleanUp() = delete(root)

    // region sending

    @Test
    fun `images are sent one after another and then deleted`() = runTest {
        val env = started()
        env.sender.gate = CompletableDeferred()
        env.save("one", "two")
        runCurrent()
        assertEquals(listOf<String?>("one"), env.sent)
        env.sender.progress(60)
        runCurrent()
        assertEquals(listOf(UploadState.Uploading(60), UploadState.Waiting), env.states())

        env.sender.gate!!.complete(Unit)
        runCurrent()

        assertEquals(listOf<String?>("one", "two"), env.sent)
        env.queue.uploads.first().forEach { upload ->
            assertIs<UploadState.Finished>(upload.state)
            assertEquals("small", SystemFileSystem.source(upload.picture!!).buffered().use { it.readString() })
        }
    }

    @Test
    fun `a retry after a lost answer sends the same bytes with the same key`() = runTest {
        val env = started()
        env.sender.answers += SendResult.NotNow()
        env.save("one")
        runCurrent()
        assertEquals(listOf<UploadState>(UploadState.WaitingForServer), env.states())

        advanceTimeBy(5.seconds + 1.seconds)

        val (first, second) = env.sender.requests.map { it.upload }
        assertEquals(first, second)
        assertIs<UploadState.Finished>(env.only().state)
    }

    @Test
    fun `the same key is used after a restart in the middle of an upload`() = runTest {
        val env = started()
        env.sender.gate = CompletableDeferred()
        env.save("one")
        runCurrent()

        val restarted = started()

        assertEquals(env.sender.requests.single().upload.key, restarted.sender.requests.single().upload.key)
        assertIs<UploadState.Finished>(restarted.only().state)
    }

    @Test
    fun `one image without an answer does not hold up the others`() = runTest {
        val env = started()
        env.sender.answers += SendResult.NotNow()
        env.save("one", "two")
        runCurrent()

        assertEquals(listOf<String?>("one", "two"), env.sent)
        assertEquals(UploadState.WaitingForServer, env.states().first())
    }

    @Test
    fun `pauses get longer up to a minute`() = runTest {
        val env = started()
        repeat(100) { env.sender.answers += SendResult.NotNow() }
        env.save("one")
        // At 0, 5, 15, 35, 75 seconds, then every 60.
        advanceTimeBy(76.seconds)
        assertEquals(5, env.sent.size)
        advanceTimeBy(120.seconds)
        assertEquals(7, env.sent.size)
    }

    @Test
    fun `the server can say when to come back`() = runTest {
        val env = started()
        env.sender.answers += SendResult.NotNow(30.seconds)
        env.save("one")
        advanceTimeBy(29.seconds)
        assertEquals(1, env.sent.size)
        advanceTimeBy(2.seconds)
        assertEquals(2, env.sent.size)
    }

    @Test
    fun `heic is converted once and only the converted image is sent`() = runTest {
        val env = started()
        env.sender.answers += SendResult.NotNow()
        env.save("heic")
        advanceTimeBy(6.seconds)

        assertEquals(listOf(ImageFormat.JPEG, ImageFormat.JPEG), env.sender.requests.map { it.upload.image.format })
        assertEquals(9L, env.sender.requests.first().upload.image.sizeBytes)
    }

    @Test
    fun `heic this phone cannot read says so`() = runTest {
        val env = started()
        env.images.canRead = false
        env.save("heic")
        runCurrent()

        assertEquals(listOf<UploadState>(UploadState.Failed(UploadProblem.UNREADABLE)), env.states())
        assertEquals(emptyList(), env.sent)
    }

    // endregion

    // region cropping, MOB-IMG-5 and 6

    private val part = CropRect(1, 0, 2, 2)

    @Test
    fun `only the cropped part is sent and it is cut once`() = runTest {
        val env = started()
        env.sender.answers += SendResult.NotNow()
        env.save("the whole screen", crop = part)
        advanceTimeBy(6.seconds)

        assertEquals(listOf(part), env.images.crops)
        assertEquals(List(2) { CROPPED.length.toLong() }, env.sender.requests.map { it.upload.image.sizeBytes })
        assertEquals(1, env.sender.requests.map { it.upload.key }.distinct().size)
    }

    @Test
    fun `a heic is cropped without being converted before`() = runTest {
        val env = started()
        env.save("heic", crop = part)
        runCurrent()

        assertEquals(listOf(part), env.images.crops)
        assertEquals(CROPPED.length.toLong(), env.sender.requests.single().upload.image.sizeBytes)
    }

    @Test
    fun `an image that was cut before the app ended is not cut again`() = runTest {
        val env = started()
        env.server.lose()
        env.save("the whole screen", crop = part)
        SystemFileSystem.sink(env.store.uploads.value!!.single().file).buffered().use { it.writeString(CROPPED) }

        env.server.connection.value = env.server.connected()
        runCurrent()

        assertEquals(emptyList(), env.images.crops)
        assertEquals(2, env.sender.requests.single().upload.image.width)
    }

    @Test
    fun `an image that cannot be cropped is never sent as a whole`() = runTest {
        val env = started()
        env.images.canRead = false
        env.save("the whole screen", crop = part)
        runCurrent()

        assertEquals(listOf<UploadState>(UploadState.Failed(UploadProblem.UNREADABLE)), env.states())
        assertEquals(emptyList(), env.sent)
    }

    @Test
    fun `the queue shows only the part until it is cut`() = runTest {
        val env = started()
        env.server.lose()
        env.save("the whole screen", crop = part)

        assertEquals(part, env.only().crop)
        assertEquals(part, UploadTestEnv(this, root).apply { store.load() }.store.uploads.value!!.single().crop, "after a restart")
    }

    // endregion

    // region without the server, MOB-IMG-10

    @Test
    fun `without the server images wait and go by themselves when it answers`() = runTest {
        val env = started()
        env.server.lose()
        env.save("one")
        advanceTimeBy(1.hours)
        assertEquals(listOf<UploadState>(UploadState.WaitingForServer), env.states())
        assertEquals(emptyList(), env.sent)

        env.server.connection.value = env.server.connected()
        runCurrent()

        assertEquals(1, env.sent.size)
    }

    @Test
    fun `when the server is reached anew nobody waits for a pause`() = runTest {
        val env = started()
        env.sender.answers += SendResult.NotNow()
        env.save("one")
        runCurrent()

        env.server.connection.value = env.server.connected()
        runCurrent()

        assertEquals(2, env.sent.size)
    }

    @Test
    fun `a deleted collection becomes unsorted and the queue knows its name`() = runTest {
        val env = started()
        env.sender.answers += SendResult.CollectionGone
        env.save("one")
        runCurrent()

        assertEquals(listOf(UploadTarget("m", "Mountains"), UploadTarget()), env.sender.requests.map { it.upload.target })
        assertEquals(1, env.sender.requests.map { it.upload.key }.distinct().size)
        assertEquals("Mountains", env.only().missingCollection)
        assertIs<UploadState.Finished>(env.only().state)
    }

    private val inPeaks = UploadTarget("m", "Mountains", "p", "Peaks")

    @Test
    fun `without its deleted section an image goes to the collection at once with the same key`() = runTest {
        val env = started()
        env.sender.answers += SendResult.SectionGone
        env.save("one", target = inPeaks)
        runCurrent()

        assertEquals(listOf(inPeaks, UploadTarget("m", "Mountains")), env.sender.requests.map { it.upload.target })
        assertEquals(1, env.sender.requests.map { it.upload.key }.distinct().size)
        assertEquals("Peaks", env.only().missingSection)
        assertEquals(null, env.only().missingCollection)
        assertIs<UploadState.Finished>(env.only().state)
    }

    @Test
    fun `section and collection deleted one after the other lead to unsorted`() = runTest {
        val env = started()
        env.sender.answers += SendResult.SectionGone
        env.sender.answers += SendResult.CollectionGone
        env.save("one", target = inPeaks)
        runCurrent()

        assertEquals(listOf(inPeaks, UploadTarget("m", "Mountains"), UploadTarget()), env.sender.requests.map { it.upload.target })
        assertEquals(1, env.sender.requests.map { it.upload.key }.distinct().size)
        assertEquals("Mountains" to null, env.only().missingCollection to env.only().missingSection)
    }

    @Test
    fun `after undo the collection takes images again and the one sent meanwhile stays in unsorted`() = runTest {
        val env = started()
        env.sender.answers += SendResult.CollectionGone
        env.save("one")
        runCurrent()
        // The collection is back: nothing is told to the queue, the server simply accepts it again.
        env.save("two")
        runCurrent()

        val targets = env.sender.requests.map { it.upload.name to it.upload.target }
        val mountains = UploadTarget("m", "Mountains")
        assertEquals(listOf("one" to mountains, "one" to UploadTarget(), "two" to mountains), targets)
    }

    @Test
    fun `retry now ends the pauses and looks for the server`() = runTest {
        val env = started()
        env.sender.answers += SendResult.NotNow()
        env.save("one")
        runCurrent()
        env.queue.retryNow()
        runCurrent()
        assertEquals(2, env.sent.size)

        env.server.lose()
        env.queue.retryNow()
        assertEquals(1, env.server.tries)
    }

    // endregion

    // region what the user decides, MOB-IMG-12

    @Test
    fun `a duplicate waits for the user and save anyway uses the same key`() = runTest {
        val env = started()
        env.sender.answers += SendResult.Duplicate("item", collectionId = "hidden")
        env.save("one")
        advanceTimeBy(1.hours)
        assertEquals(listOf<UploadState>(UploadState.AlreadySaved("item", "hidden")), env.states())
        assertEquals(1, env.sent.size)

        env.queue.saveAnyway(env.only().id)
        runCurrent()

        val (first, second) = env.sender.requests.map { it.upload }
        assertEquals(first.copy(savesDuplicate = true), second)
        assertIs<UploadState.Finished>(env.only().state)
    }

    @Test
    fun `a refusal stays with its reason also after a restart and only some can be tried again`() = runTest {
        val env = started()
        env.sender.answers += listOf(SendResult.Refused(UploadProblem.TOO_LARGE), SendResult.Refused(UploadProblem.DISK_FULL))
        env.save("one", "two")
        runCurrent()

        val restarted = started()
        val expected = listOf<UploadState>(UploadState.Failed(UploadProblem.TOO_LARGE), UploadState.Failed(UploadProblem.DISK_FULL))
        assertEquals(expected, restarted.states())
        restarted.queue.uploads.first().forEach { restarted.queue.retry(it.id) }
        runCurrent()

        assertEquals(listOf<String?>("two"), restarted.sent)
    }

    @Test
    fun `what waits can be deleted but not what is being sent`() = runTest {
        val env = started()
        env.sender.gate = CompletableDeferred()
        env.save("one", "two")
        runCurrent()

        env.queue.uploads.first().forEach { env.queue.delete(it.id) }
        runCurrent()

        assertEquals(listOf<UploadState>(UploadState.Uploading(0)), env.states())
    }

    @Test
    fun `finished uploads are listed for a day`() = runTest {
        val env = started()
        env.save("one")
        advanceTimeBy(1.days - 1.seconds)
        assertEquals(1, env.states().size)
        advanceTimeBy(2.seconds)
        runCurrent()

        assertEquals(emptyList(), env.states())
        assertEquals(emptyList(), SystemFileSystem.list(Path(root, "uploads")).toList())
    }

    // endregion

    // region whose images, MOB-CONN-9 and 10

    @Test
    fun `an ended session stops the upload and the same user continues it`() = runTest {
        val env = started()
        env.sender.gate = CompletableDeferred()
        env.save("one")
        runCurrent()

        env.auth.authState.value = AuthState.Unauthenticated("key", AuthState.Reason.SESSION_REVOKED, userId = "alex")
        runCurrent()
        assertEquals(1, env.sender.ended)
        assertEquals(listOf<UploadState>(UploadState.WaitingForSignIn), env.states())

        env.sender.gate = null
        env.auth.authState.value = AuthState.Authenticated("key", "alex")
        runCurrent()

        assertIs<UploadState.Finished>(env.only().state)
    }

    @Test
    fun `another user never sends them and they are deleted`() = runTest {
        val env = started()
        env.server.lose()
        env.save("one")
        env.auth.authState.value = AuthState.Unauthenticated("key", AuthState.Reason.SESSION_EXPIRED, userId = "alex")
        runCurrent()

        env.auth.authState.value = AuthState.Authenticated("key", "bea")
        env.server.connection.value = env.server.connected()
        runCurrent()

        assertEquals(emptyList(), env.sent)
        assertEquals(emptyList(), SystemFileSystem.list(Path(root, "uploads")).toList())
    }

    @Test
    fun `another server never gets them`() = runTest {
        val env = started()
        env.server.current.value = env.server.home.copy(id = "other")
        env.save("one")
        runCurrent()

        assertEquals(emptyList(), env.sent)
    }

    @Test
    fun `a session that cannot be read deletes nothing`() = runTest {
        val env = started()
        env.server.lose()
        env.save("one")
        env.auth.authState.value = AuthState.Unauthenticated("key", AuthState.Reason.NO_SESSION)
        runCurrent()
        assertEquals(emptyList(), env.states(), "nobody is signed in, so nobody sees them")

        env.auth.authState.value = AuthState.Authenticated("key", "alex")
        runCurrent()

        assertEquals(1, env.states().size)
    }

    @Test
    fun `deleting everything ends the upload that runs`() = runTest {
        val env = started()
        env.sender.gate = CompletableDeferred()
        env.save("one")
        runCurrent()

        env.queue.deleteAll()
        runCurrent()

        assertEquals(1, env.sender.ended)
        assertEquals(emptyList(), env.states())
        assertNull(env.engine.running.value)
    }

    // endregion

    // region background

    @Test
    fun `a save begins at once and a start only keeps the plan`() = runTest {
        val env = started()
        env.server.lose()
        env.save("one")
        runCurrent()
        assertEquals(listOf(true), env.background.plans)

        val restarted = env()
        restarted.server.lose()
        restarted.engine.start()
        runCurrent()

        assertEquals(listOf(false), restarted.background.plans)
    }

    @Test
    fun `a round ends when all is sent`() = runTest {
        val env = started()
        env.sender.gate = CompletableDeferred()
        env.save("one", "two")
        val round = async { env.engine.run() }
        runCurrent()
        assertFalse(round.isCompleted)

        env.sender.gate!!.complete(Unit)

        assertFalse(round.await())
        assertEquals(2, env.sent.size)
    }

    @Test
    fun `a round without the server looks for it and asks for another one`() = runTest {
        val env = started()
        env.server.lose()
        env.save("one")
        runCurrent()

        assertTrue(env.engine.run())
        assertEquals(1, env.server.tries)
    }

    @Test
    fun `a round after which images pause asks for another one`() = runTest {
        val env = started()
        repeat(9) { env.sender.answers += SendResult.NotNow() }
        env.save("one", "two")

        assertTrue(env.engine.run())
    }

    @Test
    fun `there is no other round for images that need the user or a sign-in`() = runTest {
        val env = started()
        env.sender.answers += SendResult.Duplicate("item")
        env.save("one")
        runCurrent()
        assertFalse(env.engine.run())

        env.auth.authState.value = AuthState.Unauthenticated("key", AuthState.Reason.SESSION_REVOKED, userId = "alex")
        env.save("two")
        assertFalse(env.engine.run())
    }

    @Test
    fun `without room for the result it is not sent again and again`() = runTest {
        val env = started()
        env.save("one")
        env.sync.failsAt = env.sync.calls
        runCurrent()

        assertEquals(1, env.sent.size)
        advanceTimeBy(6.seconds)
        assertIs<UploadState.Finished>(env.only().state)
    }

    // endregion

    // region Wi-Fi only (MOB-IMG-11)

    private val mobile = LinkStatus(connected = true, fingerprint = "mobile")
    private val wifi = LinkStatus(connected = true, fingerprint = "wifi", onWifi = true)

    @Test
    fun `with wi-fi only images wait without wi-fi and go as soon as there is one`() = runTest {
        val env = started()
        env.settings.wifiOnly.value = true
        env.link.value = mobile
        runCurrent()
        env.save("a")
        runCurrent()
        assertEquals(listOf<UploadState>(UploadState.WaitingForWifi), env.states())
        assertEquals(emptyList(), env.sent)

        env.link.value = wifi
        runCurrent()

        assertEquals(listOf("a"), env.sent)
    }

    @Test
    fun `without the setting any connection will do`() = runTest {
        val env = started()
        env.link.value = mobile
        env.save("a")
        runCurrent()

        assertEquals(listOf("a"), env.sent)
    }

    @Test
    fun `an upload ends when the wi-fi goes and starts again with the next one`() = runTest {
        val env = started()
        env.settings.wifiOnly.value = true
        env.sender.gate = CompletableDeferred()
        env.save("a")
        runCurrent()

        env.link.value = mobile
        runCurrent()
        assertEquals(1, env.sender.ended)
        assertEquals(listOf<UploadState>(UploadState.WaitingForWifi), env.states())

        env.sender.gate = null
        env.link.value = wifi
        runCurrent()
        assertEquals(listOf("a", "a"), env.sent)
        assertEquals(1, env.sender.requests.map { it.upload.key }.distinct().size)
    }

    @Test
    fun `nothing is sent before the setting was read`() = runTest {
        val env = env()
        env.settings.wifiOnly.value = null
        env.engine.start()
        env.save("a")
        runCurrent()
        assertEquals(emptyList(), env.sent)

        env.settings.wifiOnly.value = false
        runCurrent()

        assertEquals(listOf("a"), env.sent)
    }

    @Test
    fun `changing the setting plans the background anew while something waits`() = runTest {
        val env = started()
        env.settings.wifiOnly.value = true
        runCurrent()
        assertEquals(emptyList(), env.background.plans)

        env.link.value = mobile
        runCurrent()
        env.save("a")
        runCurrent()
        env.settings.wifiOnly.value = false
        runCurrent()

        assertEquals(listOf(true, true), env.background.plans)
    }

    // endregion
}
