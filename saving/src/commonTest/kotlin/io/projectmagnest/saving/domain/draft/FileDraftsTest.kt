package io.projectmagnest.saving.domain.draft

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSource
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readByteArray
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.files.local.NoBackupFolder
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.ImageInspector
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.localimages.ScreenshotDetector
import io.projectmagnest.saving.domain.frame.FoundFrame
import io.projectmagnest.saving.domain.frame.FrameFinder
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private val Jpeg = byteArrayOf(-1, -40, -1, -31) + ByteArray(200_000) { it.toByte() }

/** Images of another app, by address. */
private class FakeSharedImages : SharedImages {
    val images = mutableMapOf<String, () -> RawSource>()
    val opened = mutableListOf<String>()

    override fun open(address: String): SharedImage? {
        opened += address
        return images[address]?.let { SharedImage("$address.jpg", it()) }
    }
}

/** Takes every file for an image, unless told otherwise. */
private class FakeInspector(var isDamaged: Boolean = false) : ImageInspector {
    override suspend fun inspect(file: Path): LocalImage? =
        if (isDamaged) null else LocalImage(ImageFormat.JPEG, SystemFileSystem.metadataOrNull(file)!!.size, 40, 30, false)
}

private object FakeFrames : FrameFinder {
    override suspend fun find(file: Path, image: LocalImage) = FoundFrame(CropRect(0, 1, 40, 20), isSure = true)
}

/** Says which name it was asked about. */
private object FakeScreenshots : ScreenshotDetector {
    override suspend fun detect(file: Path, image: LocalImage, name: String?) = Screenshot("app of $name")
}

/** Ends like an image whose app was closed in the middle, or never ends at all. */
private class StrangeSource(private val bytes: Long, private val breaks: Boolean) : RawSource {
    private val start = Buffer().apply { write(Jpeg, 0, 64) }
    private var given = 0L
    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        if (!start.exhausted()) return start.readAtMostTo(sink, byteCount)
        if (given >= bytes) if (breaks) throw IOException("gone") else return -1
        sink.write(ByteArray(byteCount.toInt()))
        given += byteCount
        return byteCount
    }
    override fun close() = Unit
}

/** MOB-IMG-1 and 9: images are copied at once, and nothing stays behind. */
@OptIn(ExperimentalCoroutinesApi::class)
class FileDraftsTest {

    private val root = Path(SystemTemporaryDirectory, "drafts-test-${Random.nextLong()}")
    private val shared = FakeSharedImages().apply { images["a"] = { Buffer().apply { write(Jpeg) } } }
    private val inspector = FakeInspector()

    private fun TestScope.drafts() = FileDrafts(
        shared,
        inspector,
        FakeScreenshots,
        FakeFrames,
        object : NoBackupFolder {
            override val path = root
        },
        TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
        DraftLimits(maxBytes = 1_000_000),
        backgroundScope,
    )

    private fun files(folder: Path = root): List<Path> =
        if (!SystemFileSystem.exists(folder)) {
            emptyList()
        } else {
            SystemFileSystem.list(folder).flatMap { if (SystemFileSystem.metadataOrNull(it)!!.isDirectory) files(it) else listOf(it) }
        }

    private fun delete(path: Path) {
        if (SystemFileSystem.metadataOrNull(path)?.isDirectory == true) SystemFileSystem.list(path).forEach(::delete)
        SystemFileSystem.delete(path, mustExist = false)
    }

    @AfterTest
    fun cleanUp() = delete(root)

    @Test
    fun `an image is copied byte by byte and described`() = runTest {
        val ready = assertIs<DraftResult.Ready>(drafts().copy("d", 0, "a"))

        assertContentEquals(Jpeg, SystemFileSystem.source(ready.draft.file).buffered().use { it.readByteArray() })
        assertEquals("a.jpg", ready.draft.name)
        assertEquals(Screenshot("app of a.jpg"), ready.draft.screenshot)
        assertEquals(CropRect(0, 1, 40, 20), ready.draft.frame?.rect)
        assertEquals(Jpeg.size.toLong(), ready.draft.image.sizeBytes)
        assertEquals(1, files().size)
    }

    @Test
    fun `cancel leaves no file behind`() = runTest {
        val drafts = drafts()
        drafts.copy("d", 0, "a")
        drafts.copy("d", 1, "a")

        drafts.discard("d")
        runCurrent()

        assertEquals(emptyList(), files())
        assertTrue(SystemFileSystem.list(Path(root, "drafts")).isEmpty())
    }

    @Test
    fun `an image that arrives after cancel is not written`() = runTest {
        val drafts = drafts()
        drafts.discard("d")
        runCurrent()

        assertIs<DraftResult.Refused>(drafts.copy("d", 0, "a"))
        assertEquals(emptyList(), files())
    }

    @Test
    fun `a draft that was handed over is not deleted afterwards`() = runTest {
        val drafts = drafts()
        drafts.copy("d", 0, "a")
        val target = Path(root, "taken")

        val isTaken = drafts.handOver("d") { folder ->
            SystemFileSystem.atomicMove(folder, target)
            true
        }
        drafts.discard("d")
        runCurrent()

        assertTrue(isTaken)
        assertEquals(1, files(target).size)
    }

    @Test
    fun `a draft nobody takes stays and can be cancelled`() = runTest {
        val drafts = drafts()
        drafts.copy("d", 0, "a")

        assertEquals(false, drafts.handOver("d") { false })
        assertEquals(1, files().size)
        drafts.discard("d")
        runCurrent()

        assertEquals(emptyList(), files())
        assertEquals(false, drafts.handOver("d") { true }, "after cancel there is nothing to take")
    }

    @Test
    fun `cancelling one share keeps the images of another`() = runTest {
        val drafts = drafts()
        drafts.copy("one", 0, "a")
        drafts.copy("two", 0, "a")

        drafts.discard("one")
        runCurrent()

        assertEquals(1, files().size)
    }

    @Test
    fun `a copy stops when its sheet is gone`() = runTest {
        shared.images["endless"] = { StrangeSource(Long.MAX_VALUE, breaks = false) }
        val drafts = drafts()
        val copy = async(StandardTestDispatcher(testScheduler)) { drafts.copy("d", 0, "endless") }
        copy.cancel()
        drafts.discard("d")
        runCurrent()

        assertTrue(copy.isCancelled)
        assertEquals(emptyList(), files())
    }

    // region refused

    @Test
    fun `what is no image is refused before it is copied`() = runTest {
        shared.images["text"] = { Buffer().apply { write("no image".encodeToByteArray()) } }

        assertEquals(DraftResult.Refused(Refusal.NOT_SUPPORTED), drafts().copy("d", 0, "text"))
        assertEquals(emptyList(), files())
    }

    @Test
    fun `a damaged image is refused and deleted`() = runTest {
        inspector.isDamaged = true

        assertEquals(DraftResult.Refused(Refusal.NOT_SUPPORTED), drafts().copy("d", 0, "a"))
        assertEquals(emptyList(), files())
    }

    @Test
    fun `an image that cannot be opened or breaks off is refused`() = runTest {
        shared.images["breaks"] = { StrangeSource(300_000, breaks = true) }
        val drafts = drafts()

        assertEquals(DraftResult.Refused(Refusal.UNREADABLE), drafts.copy("d", 0, "unknown"))
        assertEquals(DraftResult.Refused(Refusal.UNREADABLE), drafts.copy("d", 1, "breaks"))
        assertEquals(emptyList(), files())
    }

    @Test
    fun `an image without an end does not fill the phone`() = runTest {
        shared.images["endless"] = { StrangeSource(Long.MAX_VALUE, breaks = false) }

        assertEquals(DraftResult.Refused(Refusal.TOO_LARGE), drafts().copy("d", 0, "endless"))
        assertEquals(emptyList(), files())
    }

    // endregion

    // region restart

    @Test
    fun `after a restart the copy is used even when the access has ended`() = runTest {
        drafts().copy("d", 0, "a")
        shared.images.clear()

        assertIs<DraftResult.Ready>(drafts().copy("d", 0, "a"))
    }

    @Test
    fun `leftovers of a killed sheet are deleted but not those of an open one`() = runTest {
        drafts().run {
            copy("killed", 0, "a")
            copy("restored", 0, "a")
        }
        val restarted = drafts()
        restarted.start()
        restarted.copy("restored", 0, "a")
        assertEquals(2, files().size)

        advanceTimeBy(FileDrafts.CLEAN_UP_AFTER)
        runCurrent()

        assertEquals("restored", files().single().parent!!.name)
    }

    @Test
    fun `an unfinished copy is not taken for an image`() = runTest {
        val folder = Path(root, "drafts", "d")
        SystemFileSystem.createDirectories(folder)
        SystemFileSystem.sink(Path(folder, "0.tmp")).buffered().use { it.write(Jpeg, 0, 100) }

        val ready = assertIs<DraftResult.Ready>(drafts().copy("d", 0, "a"))

        assertEquals(Jpeg.size.toLong(), ready.draft.image.sizeBytes)
        advanceUntilIdle()
    }

    // endregion
}
