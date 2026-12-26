package io.projectmagnest.uploadqueue.internal

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readString
import kotlinx.io.writeString
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.uploadqueue.NewBatch
import io.projectmagnest.uploadqueue.NewUpload
import io.projectmagnest.uploadqueue.SaveQuality
import io.projectmagnest.uploadqueue.UploadTarget
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/** MOB-IMG-8 and 10: what was saved is in the queue completely or not at all, and stays there. */
@OptIn(ExperimentalCoroutinesApi::class)
class UploadStoreTest {

    private val root = Path(SystemTemporaryDirectory, "queue-test-${Random.nextLong()}")
    private val sync = FakeSync()
    private var now = Instant.fromEpochSeconds(1_000)
    private val alex = SessionOwner("key/1", "alex")

    private fun TestScope.queue() = UploadStore(
        queueFiles(root, sync),
        TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
        object : Clock {
            override fun now() = now
        },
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

    private fun Upload.content() = SystemFileSystem.source(file).buffered().use { it.readString() }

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

        val restarted = queue().apply { load() }

        val (first, second) = restarted.uploads.value.orEmpty()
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
    fun `a screenshot is still one after a restart`() = runTest {
        val all = batch("0", "1", "2")
        val marks = listOf(Screenshot("Instagram"), Screenshot(null), null)
        val uploads = all.uploads.zip(marks) { upload, mark -> upload.copy(screenshot = mark) }
        queue().add(share("d", "one", "two", "three"), all.copy(uploads = uploads))

        val restarted = queue().apply { load() }

        assertEquals(marks, restarted.uploads.value.orEmpty().map { it.screenshot })
    }

    @Test
    fun `every image has a key of its own that survives a restart`() = runTest {
        val queue = queue()
        queue.add(share("d", "one", "two"), batch("0", "1"))
        val keys = queue.uploads.value.orEmpty().map { it.key }

        val restarted = queue().apply { load() }

        assertNotEquals(keys[0], keys[1])
        assertEquals(keys, restarted.uploads.value.orEmpty().map { it.key })
    }

    @Test
    fun `an image that was refused in the sheet does not come along`() = runTest {
        val queue = queue()
        queue.add(share("d", "one", "too large", "three"), batch("0", "2"))

        assertEquals(listOf("one", "three"), queue.uploads.value.orEmpty().map { it.content() })
        assertEquals(4, SystemFileSystem.list(queue.uploads.value.orEmpty()[0].file.parent!!).size)
    }

    @Test
    fun `the oldest share comes first and its images keep their order`() = runTest {
        val texts = Array(11) { "image $it" }
        queue().add(share("a", *texts), batch(*Array(11) { "$it" }))
        now = Instant.fromEpochSeconds(2_000)
        queue().add(share("b", "later"), batch("0"))

        val restarted = queue().apply { load() }

        assertEquals(texts.toList() + "later", restarted.uploads.value.orEmpty().map { it.content() })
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

            assertEquals(2, queue.uploads.value.orEmpty().size, "only the first share is there")
            assertTrue(SystemFileSystem.exists(Path(folder, "0")) && SystemFileSystem.exists(Path(folder, "1")))
            sync.failsAt = -1
            assertTrue(queue.add(folder, batch("0", "1")), "saving again works")
            queue.uploads.value.orEmpty().drop(2).first().file.parent!!.let(::delete)
        }
    }

    @Test
    fun `a finished upload leaves only a small picture`() = runTest {
        val queue = queue()
        queue.add(share("d", "one", "two"), batch("0", "1"))
        val upload = queue.uploads.value.orEmpty().first()
        SystemFileSystem.sink(Path("${upload.file}.small")).buffered().use { it.writeString("small") }

        queue.update(upload.id) { it.copy(outcome = Outcome.Finished(now)) }

        assertFalse(SystemFileSystem.exists(upload.file))
        val restarted = queue().apply { load() }
        assertEquals(queue.uploads.value, restarted.uploads.value)
        assertEquals(listOf("small", "two"), restarted.uploads.value.orEmpty().map { it.content() })
    }

    @Test
    fun `deleting leaves no file behind`() = runTest {
        val queue = queue()
        queue.add(share("d", "one", "two"), batch("0", "1"))
        val folder = queue.uploads.value.orEmpty().first().file.parent!!

        queue.delete { it.file.name == "0" }
        assertEquals(setOf("1", "1.json"), SystemFileSystem.list(folder).map { it.name }.toSet())
        queue.delete { true }

        assertFalse(SystemFileSystem.exists(folder))
    }

    @Test
    fun `an interrupted deletion ends with the next start`() = runTest {
        val queue = queue()
        queue.add(share("d", "one"), batch("0"))
        val file = queue.uploads.value.orEmpty().single().file
        SystemFileSystem.delete(file)

        assertEquals(emptyList(), queue().apply { load() }.uploads.value)
        assertFalse(SystemFileSystem.exists(file.parent!!))
    }

    @Test
    fun `a change of an upload that is gone is no change`() = runTest {
        assertFalse(queue().update("x/0") { it })
    }

    @Test
    fun `a description nobody understands does not stop the others and is not deleted`() = runTest {
        queue().add(share("d", "one", "two"), batch("0", "1"))
        val folder = SystemFileSystem.list(Path(root, "uploads")).single()
        SystemFileSystem.sink(Path(folder, "0.json")).buffered().use { it.writeString("{") }

        val restarted = queue().apply { load() }

        assertEquals(listOf("two"), restarted.uploads.value.orEmpty().map { it.content() })
        assertTrue(SystemFileSystem.exists(Path(folder, "0")))
    }
}
