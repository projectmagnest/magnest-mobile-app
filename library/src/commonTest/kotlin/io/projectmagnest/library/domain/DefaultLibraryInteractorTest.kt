package io.projectmagnest.library.domain

import io.projectmagnest.content.OpenedGridHolder
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ServerContact
import io.projectmagnest.files.FileUrlResolver
import io.projectmagnest.files.FilesConfig
import io.projectmagnest.library.domain.kept.KeptLibrary
import io.projectmagnest.library.domain.kept.LibraryKeeper
import io.projectmagnest.uploadqueue.UploadState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLibraryInteractorTest {

    private val uploads = FakeUploadQueue()
    private val session = object : ContentSession {
        override val source = MutableStateFlow<ContentSource?>(null)
        override val contact = MutableStateFlow(ServerContact())
        override val canEdit = MutableStateFlow(true)
        override fun findServer() = Unit
    }

    private fun TestScope.interactor(): DefaultLibraryInteractor {
        val files = FileUrlResolver(FilesConfig("api/v1/items/"), FakeServers())
        val kept = KeptLibrary(FakeLocalFiles(), Json)
        val lists = FakeImageLists(total = 60)
        val keeper = LibraryKeeper(FakeAuth(Alex.signedIn()), lists, kept, FakeKeptImages(), ContentChanges(), files, backgroundScope)
        keeper.start()
        return DefaultLibraryInteractor(lists, kept, keeper, files, OpenedGridHolder(), session, uploads, ContentChanges())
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

    /** MOB-IMG-12. */
    @Test
    fun `what has not arrived counts as open also when it needs the user`() = runTest {
        uploads.hold(UploadState.Waiting, UploadState.AlreadySaved("i"), UploadState.Finished(Instant.fromEpochSeconds(0)))

        assertEquals(2, interactor().openUploads.first())
    }
}
