package io.projectmagnest.library.domain

import io.projectmagnest.content.PlaceInCollection
import io.projectmagnest.content.RunningCompression
import io.projectmagnest.content.CompressActions
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.ShownNotice
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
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
        override val knowsSections = MutableStateFlow(true)
        override fun findServer() = Unit
    }

    private fun TestScope.interactor(): DefaultLibraryInteractor {
        val files = FileUrlResolver(FilesConfig("api/v1/items/"), FakeServers())
        val kept = KeptLibrary(FakeLocalFiles(), Json)
        val lists = FakeImageLists(total = 60)
        val keeper = LibraryKeeper(FakeAuth(Alex.signedIn()), lists, kept, FakeKeptImages(), ContentChanges(), files, backgroundScope)
        keeper.start()
        return DefaultLibraryInteractor(
            lists,
            kept,
            keeper,
            files,
            OpenedGridHolder(),
            session,
            uploads,
            ContentChanges(),
            NoEdits,
            NoEdits,
            NoEdits,
        )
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

/** Reading only. */
private object NoEdits : CollectionEditor, EditActions, CompressActions {
    override suspend fun moveToSection(
        ids: List<String>,
        collection: NamedCollection,
        to: NamedSection?,
        from: String?,
        onProgress: (Int) -> Unit,
    ) = error("not used")
    override suspend fun removeSection(collectionId: String, section: NamedSection) = error("not used")
    override val running = MutableStateFlow<RunningCompression?>(null)
    override suspend fun estimateCompression(ids: List<String>) = error("not used")
    override suspend fun compressImage(id: String) = error("not used")
    override suspend fun compressImages(ids: List<String>, originals: Int, onProgress: (Int) -> Unit) = error("not used")
    override suspend fun collectionNames() = error("not used")
    override suspend fun createCollection(texts: CollectionTexts) = error("not used")
    override suspend fun saveCollection(id: String, base: CollectionTexts, mine: CollectionTexts) = error("not used")
    override suspend fun checkCollection(id: String?, mine: CollectionTexts) = error("not used")
    override suspend fun trashCollection(id: String) = error("not used")
    override suspend fun restoreCollection(id: String) = error("not used")
    override suspend fun addToCollection(id: String, images: Map<String, PlaceInCollection?>) = error("not used")
    override suspend fun removeFromCollection(id: String, images: List<String>) = error("not used")
    override val editNotice = MutableStateFlow<ShownNotice?>(null)
    override suspend fun moveCollectionToTrash(id: String, name: String) = error("not used")
    override suspend fun moveImagesToTrash(ids: List<String>, inCollections: Int?, onProgress: (Int) -> Unit) = error("not used")
    override suspend fun addImages(ids: List<String>, collections: List<NamedCollection>, onProgress: (Int) -> Unit) = error("not used")
    override suspend fun takeOutImages(ids: List<String>, collection: NamedCollection, onProgress: (Int) -> Unit) = error("not used")
    override suspend fun addImages(id: String, images: Map<String, PlaceInCollection?>) = error("not used")
    override fun onNoticeAction(number: Long) = Unit
    override fun onNoticeSeen(number: Long) = Unit
}
