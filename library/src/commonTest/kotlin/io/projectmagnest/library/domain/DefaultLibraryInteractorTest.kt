package io.projectmagnest.library.domain

import kotlin.time.Instant
import io.projectmagnest.uploadqueue.UploadState
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.AuthState
import io.projectmagnest.files.FileUrlResolver
import io.projectmagnest.files.FilesConfig
import io.projectmagnest.library.domain.kept.KeptLibrary
import io.projectmagnest.library.domain.kept.LibraryKeeper
import io.projectmagnest.network.server.Server
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerConnection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLibraryInteractorTest {

    private val auth = FakeAuth(Alex.signedIn())
    private val servers = FakeServers()
    private val manager = FakeServerManager()
    private val service = FakeLibraryService(total = 60)
    private val uploads = FakeUploadQueue()
    private val foreground = object : AppForegroundWatch {
        override val isForeground = MutableStateFlow(true)
    }

    private fun TestScope.interactor(): DefaultLibraryInteractor {
        val files = FileUrlResolver(FilesConfig("api/v1/items/"), servers)
        val kept = KeptLibrary(FakeLocalFiles(), Json)
        val keeper = LibraryKeeper(auth, service, kept, FakeKeptImages(), files, backgroundScope)
        keeper.start()
        return DefaultLibraryInteractor(service, kept, keeper, files, manager, servers, auth, uploads, foreground)
    }

    @Test
    fun `the library belongs to the user whose session is live or ended by itself`() = runTest {
        val source = interactor().source

        assertEquals(LibrarySource(Alex, "http://192.168.1.20/"), source.first())
        auth.authState.value = Alex.ended()
        assertEquals(Alex, source.first()?.owner)
        listOf(Alex.signedOut(), AuthState.Initializing, LibraryOwner("other server", "alex").signedIn()).forEach {
            auth.authState.value = it
            assertNull(source.first())
        }
    }

    @Test
    fun `another address of the server keeps the owner and moves the previews`() = runTest {
        val interactor = interactor()
        servers.current.value = Server("https://photos.example/", id = "key/1")

        assertEquals(LibrarySource(Alex, "https://photos.example/"), interactor.source.first())
        assertEquals("https://photos.example/api/v1/items/i1/preview/small", interactor.previewUrl("i1"))
    }

    @Test
    fun `only the first page renews what is kept`() = runTest {
        val interactor = interactor()
        interactor.loadPage("50", 50)
        runCurrent()
        assertEquals(emptyList(), interactor.kept(Alex).first())

        interactor.loadPage(null, 50)
        runCurrent()

        assertEquals(List(60, ::image), interactor.kept(Alex).first())
    }

    @Test
    fun `every time the server is reached counts and a running check changes nothing`() = runTest {
        val interactor = interactor()
        val seen = mutableListOf<ServerContact>()
        backgroundScope.launch { interactor.contact.collect { seen += it } }
        val address = requireNotNull(ServerAddress.ofBaseUrl("http://192.168.1.20/"))
        fun connected() = ServerConnection.Connected(address, address.toServer("key/1"))

        listOf(connected(), ServerConnection.Checking, connected(), ServerConnection.Unreachable(offline = true, emptyList()), connected())
            .forEach {
                runCurrent()
                manager.connection.value = it
            }
        runCurrent()

        assertEquals(listOf(ServerContact(0), ServerContact(1), ServerContact(2), ServerContact(2, isLost = true), ServerContact(3)), seen)
    }

    private fun TestScope.connectedTimes(): () -> Int {
        val address = requireNotNull(ServerAddress.ofBaseUrl("http://192.168.1.20/"))
        manager.connection.value = ServerConnection.Connected(address, address.toServer("key/1"))
        var last = ServerContact()
        backgroundScope.launch { interactor().contact.collect { last = it } }
        runCurrent()
        return {
            runCurrent()
            last.times
        }
    }

    /** MOB-IMG-8: what the phone saved is in the grid without a pull, but a batch does not reload it for every image. */
    @Test
    fun `the library is loaded again once a batch of uploads has arrived`() = runTest {
        val done = UploadState.Finished(Instant.fromEpochSeconds(0))
        uploads.hold(done)
        val times = connectedTimes()
        assertEquals(1, times())

        uploads.hold(done, UploadState.Uploading(1), UploadState.Waiting)
        assertEquals(1, times())
        uploads.hold(done, done, UploadState.Waiting)
        assertEquals(1, times())
        uploads.hold(done, done, UploadState.AlreadySaved("i"))
        assertEquals(2, times())

        uploads.hold(done)
        assertEquals(2, times(), "what leaves the list after a day is no news")
    }

    @Test
    fun `the library is loaded again when the user returns to the app`() = runTest {
        val times = connectedTimes()

        foreground.isForeground.value = false
        assertEquals(1, times())
        foreground.isForeground.value = true

        assertEquals(2, times())
    }

    @Test
    fun `the server is looked for only while it is lost`() = runTest {
        val interactor = interactor()
        interactor.findServer()
        assertEquals(0, manager.tries)

        manager.connection.value = ServerConnection.Unreachable(offline = false, emptyList())
        interactor.findServer()
        assertEquals(1, manager.tries)
    }
}
