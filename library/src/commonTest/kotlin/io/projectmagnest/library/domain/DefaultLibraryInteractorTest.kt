package io.projectmagnest.library.domain

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLibraryInteractorTest {

    private val auth = FakeAuth(Alex.signedIn())
    private val servers = FakeServers()
    private val service = FakeLibraryService(total = 60)

    private fun TestScope.interactor(): DefaultLibraryInteractor {
        val files = FileUrlResolver(FilesConfig("api/v1/items/"), servers)
        val kept = KeptLibrary(FakeLocalFiles(), Json)
        val keeper = LibraryKeeper(auth, service, kept, FakeKeptImages(), files, backgroundScope)
        keeper.start()
        return DefaultLibraryInteractor(service, kept, keeper, files, servers, auth)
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
}
