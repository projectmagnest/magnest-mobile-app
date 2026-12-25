package io.projectmagnest.uploadqueue

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.files.local.NoBackupFolder
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.uploadqueue.internal.DefaultUploadQueue
import io.projectmagnest.uploadqueue.internal.FileSync
import io.projectmagnest.uploadqueue.internal.QueueFiles
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/** Counts, and fails at the call the test chooses, like a phone that turns off or has no room. */
private class FakeSync : FileSync {
    var calls = 0
    var failsAt = -1
    override fun sync(path: Path) {
        if (calls++ == failsAt) throw IOException("no room")
    }
}

/** MOB-IMG-8 and 10: what was saved is in the queue completely or not at all, and stays there. */
@OptIn(ExperimentalCoroutinesApi::class)
class UploadQueueTest {

    private val root = Path(SystemTemporaryDirectory, "queue-test-${Random.nextLong()}")
    private val sync = FakeSync()
    private var now = Instant.fromEpochSeconds(1_000)
    private val alex = SessionOwner("key/1", "alex")

    private fun TestScope.queue() = DefaultUploadQueue(
        QueueFiles(
            object : NoBackupFolder {
                override val path = root
            },
            sync,
            Json { ignoreUnknownKeys = true },
        ),
        TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
        object : Clock {
            override fun now() = now
        },
        backgroundScope,
    )

    /** A share as the sheet hands it over: one file per image, named by its number. */
    private fun share(name: String, vararg contents: String): Path {
        val folder = Path(root, "drafts", name)
        SystemFileSystem.createDirectories(folder)
        contents.forEachIndexed { index, text -> SystemFileSystem.sink(Path(folder, "$index")).buffered().use { it.writeString(text) } }
        return folder
    }

    private fun batch(vararg files: String, target: UploadTarget = UploadTarget("c", "Mountains")) = NewBatch(
        alex,
        target,
        SaveQuality.COMPRESSED,
        files.map { NewUpload(it, LocalImage(ImageFormat.PNG, 5, 4, 3, isAnimated = false), "Shot $it.png") },
    )

    private fun QueuedUpload.content() = SystemFileSystem.source(file).buffered().use { it.readString() }

    private fun delete(path: Path) {
        if (SystemFileSystem.metadataOrNull(path)?.isDirectory == true) SystemFileSystem.list(path).forEach(::delete)
        SystemFileSystem.delete(path, mustExist = false)
    }

    @AfterTest
    fun cleanUp() = delete(root)

    @Test
    fun `a share is still there after a restart with everything that was chosen`() = runTest {
        val folder = share("d", "one", "two")
        assertTrue(queue().add(folder, batch("0", "1")))

        val restarted = queue().apply { start() }
        runCurrent()

        val (first, second) = restarted.uploads.value
        assertEquals(listOf("one", "two"), listOf(first.content(), second.content()))
        assertEquals(alex, first.owner)
        assertEquals(UploadTarget("c", "Mountains"), first.target)
        assertEquals(SaveQuality.COMPRESSED, first.quality)
        assertEquals("Shot 0.png", first.name)
        assertEquals(LocalImage(ImageFormat.PNG, 5, 4, 3, isAnimated = false), first.image)
        assertEquals(now, first.addedAt)
        assertFalse(SystemFileSystem.exists(folder))
    }

    @Test
    fun `every image has a key of its own that survives a restart`() = runTest {
        val queue = queue()
        queue.add(share("d", "one", "two"), batch("0", "1"))
        val keys = queue.uploads.value.map { it.key }

        val restarted = queue().apply { start() }
        runCurrent()

        assertNotEquals(keys[0], keys[1])
        assertEquals(keys, restarted.uploads.value.map { it.key })
    }

    @Test
    fun `an image that was refused in the sheet does not come along`() = runTest {
        val queue = queue()
        queue.add(share("d", "one", "too large", "three"), batch("0", "2"))

        assertEquals(listOf("one", "three"), queue.uploads.value.map { it.content() })
        assertEquals(4, SystemFileSystem.list(queue.uploads.value[0].file.parent!!).size)
    }

    @Test
    fun `the oldest share comes first and its images keep their order`() = runTest {
        val texts = Array(11) { "image $it" }
        queue().add(share("a", *texts), batch(*Array(11) { "$it" }))
        now = Instant.fromEpochSeconds(2_000)
        queue().add(share("b", "later"), batch("0"))

        val restarted = queue().apply { start() }
        runCurrent()

        assertEquals(texts.toList() + "later", restarted.uploads.value.map { it.content() })
    }

    @Test
    fun `without room nothing is added and the share stays as it was`() = runTest {
        queue().add(share("count", "one", "two"), batch("0", "1"))
        val steps = sync.calls
        // The last call comes after the move: the share is in the queue by then.
        repeat(steps - 1) { step ->
            sync.calls = 0
            sync.failsAt = step
            val folder = share("d$step", "one", "two")
            val queue = queue()

            assertFalse(queue.add(folder, batch("0", "1")), "step $step")

            assertEquals(2, queue.uploads.value.size, "only the first share is there")
            assertTrue(SystemFileSystem.exists(Path(folder, "0")) && SystemFileSystem.exists(Path(folder, "1")))
            sync.failsAt = -1
            assertTrue(queue.add(folder, batch("0", "1")), "saving again works")
            queue.uploads.value.drop(2).first().file.parent!!.let(::delete)
        }
    }

    @Test
    fun `a description nobody understands does not stop the others and is not deleted`() = runTest {
        queue().add(share("d", "one", "two"), batch("0", "1"))
        val folder = SystemFileSystem.list(Path(root, "uploads")).single()
        SystemFileSystem.sink(Path(folder, "0.json")).buffered().use { it.writeString("{") }

        val restarted = queue().apply { start() }
        runCurrent()

        assertEquals(listOf("two"), restarted.uploads.value.map { it.content() })
        assertTrue(SystemFileSystem.exists(Path(folder, "0")))
    }
}
