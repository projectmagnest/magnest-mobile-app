package io.projectmagnest.item.domain.export

import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ImageConversion
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ServerContact
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.StoredImageResult
import io.projectmagnest.content.StoredImages
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.files.local.CacheFolder
import io.projectmagnest.network.server.Server
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readByteArray
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** MOB-LIB-10. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultImageExportTest {

    private val root = Path(SystemTemporaryDirectory, "export-test-${Random.nextLong()}")
    private val alex = SessionOwner("s1", "alex")
    private val auth = FakeAuth(AuthState.Authenticated("s1", "alex"))
    private val session = FakeSession(ContentSource(alex, "http://home/"))
    private val changes = ContentChanges()
    private val gallery = FakeGallery()
    private val stored = FakeStored(root)
    private val image = ExportImage("a", "First light", StoredFile("jpeg", 3))
    private var time = 10_000_000L

    private class FakeAuth(state: AuthState) : AuthManager {
        override val authState = MutableStateFlow(state)
        override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) = Unit
        override suspend fun signOut() = Unit
        override suspend fun forget(serverId: String) = Unit
    }

    private class FakeSession(source: ContentSource?) : ContentSession {
        override val source = MutableStateFlow(source)
        override val contact = MutableStateFlow(ServerContact(times = 1))
        override val canEdit = MutableStateFlow(true)
        override val knowsSections = MutableStateFlow(true)
        override fun findServer() = Unit
    }

    private class FakeGallery : PhoneGallery {
        val saved = mutableListOf<Pair<String, String>>()
        var works = true
        override suspend fun save(file: Path, fileName: String, mimeType: String): Boolean {
            check(SystemFileSystem.exists(file))
            if (works) saved += fileName to mimeType
            return works
        }
    }

    private class FakeStored(private val root: Path) : StoredImages {
        var failure: ListFailure? = null
        var takes: Duration = Duration.ZERO
        val converted = mutableListOf<Path>()

        override suspend fun get(owner: SessionOwner, imageId: String, file: StoredFile?) = file("$imageId.3.jpeg")

        override suspend fun convert(owner: SessionOwner, imageId: String, to: ImageConversion) =
            file("$imageId-converted.${to.format}").also { if (it is StoredImageResult.Ready) converted += it.path }

        private suspend fun file(name: String): StoredImageResult {
            delay(takes)
            failure?.let { return StoredImageResult.Failed(it) }
            SystemFileSystem.createDirectories(root)
            val path = Path(root, name)
            SystemFileSystem.sink(path).buffered().use { it.write(byteArrayOf(1, 2, 3)) }
            return StoredImageResult.Ready(path)
        }
    }

    private fun TestScope.copies() = SharedCopies(
        auth,
        object : CacheFolder {
            override val path = root
        },
        TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
        backgroundScope,
    ).apply { now = { time } }

    private fun TestScope.export(copies: SharedCopies = copies()) =
        DefaultImageExport(stored, copies, gallery, session, changes, TestDispatcherProvider(StandardTestDispatcher(testScheduler)), this)

    private fun shared() = Path(root, "shared-images").let { if (SystemFileSystem.exists(it)) SystemFileSystem.list(it).size else 0 }

    private fun delete(path: Path) {
        if (SystemFileSystem.metadataOrNull(path)?.isDirectory == true) SystemFileSystem.list(path).forEach(::delete)
        SystemFileSystem.delete(path, mustExist = false)
    }

    @AfterTest
    fun cleanUp() = delete(root)

    @Test
    fun `another app gets a copy with a proper name`() = runTest {
        val shared = assertNotNull(export().share(image))

        assertEquals("First light.jpg", shared.path.name)
        assertEquals("image/jpeg", shared.mimeType)
        assertEquals(3, SystemFileSystem.source(shared.path).buffered().use { it.readByteArray() }.size)
    }

    @Test
    fun `copies stay for an hour`() = runTest {
        val export = export()
        export.share(image)
        time += 30.minutesInMillis
        export.share(image)
        assertEquals(2, shared())

        time += 31.minutesInMillis
        export.share(image)
        assertEquals(2, shared())
    }

    @Test
    fun `a start leaves new copies and a sign-out deletes all`() = runTest {
        export().share(image)
        copies().start()
        runCurrent()
        assertEquals(1, shared())

        auth.authState.value = AuthState.Unauthenticated("s1", AuthState.Reason.SIGNED_OUT)
        runCurrent()
        assertEquals(0, shared())
    }

    @Test
    fun `the image is saved as it is stored or converted and the converted file is deleted`() = runTest {
        val export = export()
        export.save(image, SaveFormat.STORED)
        advanceUntilIdle()
        export.save(image, SaveFormat.PNG)
        advanceUntilIdle()

        assertEquals(listOf("First light.jpg" to "image/jpeg", "First light.png" to "image/png"), gallery.saved)
        assertEquals(listOf(false), stored.converted.map { SystemFileSystem.exists(it) })
        assertEquals(ExportNotice.Saved, export.notice.value)
    }

    @Test
    fun `only what takes long says that it is running`() = runTest {
        val export = export()
        stored.takes = 5.seconds
        export.save(image, SaveFormat.JPEG)
        advanceTimeBy(500)
        assertNull(export.notice.value)
        advanceTimeBy(1_000)
        assertEquals(ExportNotice.Saving, export.notice.value)
        advanceUntilIdle()
        assertEquals(ExportNotice.Saved, export.notice.value)
    }

    @Test
    fun `failures are told apart`() = runTest {
        val export = export()
        suspend fun saved(failure: ListFailure?): ExportNotice? {
            stored.failure = failure
            export.save(image, SaveFormat.STORED)
            advanceUntilIdle()
            return export.notice.value
        }
        assertEquals(ExportNotice.NotSaved(ExportFailure.NoConnection), saved(ListFailure.Unavailable))
        assertEquals(ExportNotice.NotSaved(ExportFailure.NotAllowed), saved(ListFailure.NotAllowed))
        assertEquals(ExportNotice.NotSaved(ExportFailure.SignedOut), saved(ListFailure.SessionExpired))
        assertEquals(ExportNotice.NotSaved(ExportFailure.Gone), saved(ListFailure.Gone))
        assertEquals(setOf("a"), changes.state.value.gone)
        gallery.works = false
        assertEquals(ExportNotice.NotSaved(ExportFailure.Phone), saved(null))

        stored.failure = ListFailure.Unavailable
        assertNull(export.share(image))
        assertEquals(ExportNotice.NotShared(ExportFailure.NoConnection), export.notice.value)
    }

    private val Int.minutesInMillis get() = this * 60_000L
}
