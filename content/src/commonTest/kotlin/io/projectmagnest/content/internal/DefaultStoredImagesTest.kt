package io.projectmagnest.content.internal

import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ImageConversion
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.StoredImageResult
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.files.local.NoBackupFolder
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
import kotlinx.serialization.json.Json
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** What the item view needs of a file, and whose it is (MOB-LIB-7, 13). */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultStoredImagesTest {

    private val root = Path(SystemTemporaryDirectory, "stored-test-${Random.nextLong()}")
    private val folder = Path(root, "stored-images")
    private val texts = FakeLocalFiles()
    private val auth = FakeAuth(Alex.signedIn())

    /** Writes ten bytes, or breaks. */
    private class FakeLoader : StoredImageLoader {
        val loads = mutableListOf<String>()
        var failure: ListFailure? = null
        var breaks = false
        override suspend fun load(serverId: String, imageId: String, target: Path, to: ImageConversion?): ListFailure? {
            loads += imageId
            SystemFileSystem.sink(target).buffered().use { it.write(ByteArray(if (breaks) 5 else 10)) }
            if (breaks) throw IOException("the disk is full")
            return failure
        }
    }

    private val loader = FakeLoader()
    private val changes = ContentChanges()

    private fun TestScope.stored(): DefaultStoredImages {
        val place = object : NoBackupFolder {
            override val path = root
        }
        val dispatchers = TestDispatcherProvider(StandardTestDispatcher(testScheduler))
        return DefaultStoredImages(loader, auth, changes, place, texts, Json, dispatchers, backgroundScope)
            .apply { maxBytes = 30 }
    }

    private val jpeg = StoredFile("jpeg", 10)
    private val failed = StoredImageResult.Failed(ListFailure.Unavailable)

    private fun names(path: Path): List<String> =
        if (SystemFileSystem.exists(path)) SystemFileSystem.list(path).map { it.name }.sorted() else emptyList()

    private fun files() = names(folder).flatMap { names(Path(folder, it)) }

    private fun delete(path: Path) {
        if (SystemFileSystem.metadataOrNull(path)?.isDirectory == true) SystemFileSystem.list(path).forEach(::delete)
        SystemFileSystem.delete(path, mustExist = false)
    }

    @AfterTest
    fun cleanUp() = delete(root)

    /** MOB-LIB-12. */
    @Test
    fun `the file of an image in the trash is deleted and loaded again after undo`() = runTest {
        val stored = stored().also { it.start() }
        listOf("a", "ab").forEach { stored.get(Alex, it, jpeg) }
        changes.onRemoved(listOf("a"))
        runCurrent()
        assertEquals(listOf("ab.10.jpeg"), files())

        changes.onRestored(listOf("a"))
        assertIs<StoredImageResult.Ready>(stored.get(Alex, "a", jpeg))
        assertEquals(listOf("a", "ab", "a"), loader.loads)
    }

    @Test
    fun `a file is loaded once and found again without a server`() = runTest {
        val first = assertIs<StoredImageResult.Ready>(stored().get(Alex, "a", jpeg))
        assertEquals("a.10.jpeg", first.path.name)

        loader.failure = ListFailure.Unavailable
        assertEquals(first, stored().get(Alex, "a", jpeg))
        assertEquals(first, stored().get(Alex, "a", file = null))
        assertEquals(listOf("a"), loader.loads)
        assertEquals(failed, stored().get(Alex, "b", file = null))
    }

    @Test
    fun `a file that was compressed meanwhile is loaded again`() = runTest {
        val stored = stored()
        stored.get(Alex, "a", StoredFile("png", 99))
        stored.get(Alex, "a", jpeg)

        assertEquals(listOf("a.10.jpeg"), files())
    }

    @Test
    fun `nothing is left of a file that was not loaded completely`() = runTest {
        val stored = stored()
        loader.breaks = true
        assertEquals(failed, stored.get(Alex, "a", jpeg))
        loader.breaks = false
        loader.failure = ListFailure.Gone
        assertEquals(StoredImageResult.Failed(ListFailure.Gone), stored.get(Alex, "a", jpeg))

        assertEquals(emptyList(), files())
    }

    @Test
    fun `when there is no room the one that was not used longest goes`() = runTest {
        listOf("a", "b", "c").forEach { stored().get(Alex, it, jpeg) }
        // After a restart too.
        stored().get(Alex, "a", jpeg)
        stored().get(Alex, "d", jpeg)

        assertEquals(listOf("a.10.jpeg", "c.10.jpeg", "d.10.jpeg"), files())
    }

    @Test
    fun `a file larger than the room is still shown`() = runTest {
        val stored = stored().apply { maxBytes = 5 }
        stored.get(Alex, "a", jpeg)
        assertIs<StoredImageResult.Ready>(stored.get(Alex, "b", jpeg))

        assertEquals(listOf("b.10.jpeg"), files())
    }

    @Test
    fun `an ended session keeps the files and a sign-out deletes them`() = runTest {
        val stored = stored()
        stored.start()
        stored.get(Alex, "a", jpeg)
        auth.authState.value = Alex.ended()
        runCurrent()
        assertEquals(1, files().size)

        auth.authState.value = Alex.signedOut()
        runCurrent()

        assertEquals(emptyList(), names(folder))
        assertEquals(emptySet(), texts.texts.keys)
    }

    @Test
    fun `another user finds nothing of the one before`() = runTest {
        val stored = stored()
        stored.start()
        stored.get(Alex, "a", jpeg)
        val sam = SessionOwner(Alex.serverId, "sam")
        auth.authState.value = AuthState.Authenticated(sam.serverId, sam.userId)
        runCurrent()

        assertEquals(emptyList(), files())
        assertEquals(failed, stored.get(sam, "a", file = null))
    }

    @Test
    fun `a converted file is new every time and nothing of it is kept`() = runTest {
        val converted = Path(root, "converted-images")
        val stored = stored()
        val first = assertIs<StoredImageResult.Ready>(stored.convert(Alex, "a", ImageConversion.PNG))
        val second = assertIs<StoredImageResult.Ready>(stored.convert(Alex, "a", ImageConversion.PNG))
        assertEquals(2, setOf(first.path, second.path).size)
        assertEquals(emptyList(), files())

        loader.breaks = true
        assertEquals(failed, stored.convert(Alex, "a", ImageConversion.JPEG))
        assertEquals(2, names(converted).size)

        stored().start()
        runCurrent()
        assertEquals(emptyList(), names(converted))
    }

    /** After compressing, the phone must not keep the original (MOB-LIB-11). */
    @Test
    fun `the original of an image that was compressed is deleted`() = runTest {
        val stored = stored().also { it.start() }
        listOf("a", "b").forEach { stored.get(Alex, it, jpeg) }

        changes.onCompressed(listOf("a"))
        runCurrent()

        assertEquals(listOf("b.10.jpeg"), files())
    }

    /** A run of the web app, or from before the app was closed. */
    @Test
    fun `when nobody knows which images were compressed all files are deleted`() = runTest {
        val stored = stored().also { it.start() }
        listOf("a", "b").forEach { stored.get(Alex, it, jpeg) }

        changes.onFilesOutdated(null)
        runCurrent()

        assertEquals(emptyList(), files())
    }
}
