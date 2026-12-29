package io.projectmagnest.collections.domain

import io.projectmagnest.content.HiddenTrash
import io.projectmagnest.content.PlaceInCollection
import io.projectmagnest.content.RunningCompression
import io.projectmagnest.content.CompressActions
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.ShownNotice
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.OpenedGridHolder
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.collections.domain.kept.CollectionsKeeper
import io.projectmagnest.collections.domain.kept.KeptCollections
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.CollectionLists
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ImageLists
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.SectionEditor
import io.projectmagnest.content.Section
import io.projectmagnest.content.SectionLists
import io.projectmagnest.content.SectionResult
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.content.ServerContact
import io.projectmagnest.content.ServerImage
import io.projectmagnest.files.FileUrlResolver
import io.projectmagnest.files.FilesConfig
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-LIB-13: the first 100 collections stay on the phone, and only for their owner. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultCollectionsInteractorTest {

    private val alex = SessionOwner("key/1", "alex")
    private val bea = SessionOwner("key/1", "bea")
    private val files = FakeLocalFiles()
    private val auth = FakeAuth(alex.signedIn())
    private var answer: ListPageResult<CollectionEntry> = ListPageResult.Loaded(entries(2), null)

    private var changes = ContentChanges()
    private val grids = mutableListOf<ImageGrid>()

    private fun entries(collections: Int): List<CollectionEntry> = listOf(CollectionEntry.Unsorted(3, listOf("u1", "u2"))) +
        List(collections) { CollectionEntry.Collection("c$it", "Name $it", "Words".takeIf { _ -> it == 0 }, 5L + it, listOf("i$it")) }

    /** Each call is a new start of the app over the same [files]. */
    private fun TestScope.interactor(): DefaultCollectionsInteractor {
        val kept = KeptCollections(files, Json)
        changes = ContentChanges()
        val keeper = CollectionsKeeper(auth, kept, changes, backgroundScope).also { it.start() }
        val lists = object : CollectionLists {
            override suspend fun page(cursor: String?, size: Int) = answer
            override suspend fun entry(id: String?) = CollectionEntryResult.Failed(ListFailure.Gone)
        }
        val images = object : ImageLists {
            override suspend fun page(grid: ImageGrid, cursor: String?, size: Int): ListPageResult<ServerImage> {
                grids += grid
                return ListPageResult.Failed(ListFailure.Gone)
            }
        }
        val sections = object : SectionLists {
            override fun kept(collectionId: String) = MutableStateFlow<List<Section>?>(null)
            override suspend fun sections(collectionId: String) = SectionsResult.Failed(ListFailure.Gone)
            override suspend fun section(collectionId: String, id: String) = SectionResult.Failed(ListFailure.SectionGone)
        }
        val session = object : ContentSession {
            override val source = MutableStateFlow<ContentSource?>(null)
            override val contact = MutableStateFlow(ServerContact())
            override val canEdit = MutableStateFlow(true)
            override val knowsSections = MutableStateFlow(true)
            override fun findServer() = Unit
        }
        val servers = object : ServerProvider {
            override val current = MutableStateFlow<Server?>(Server("http://nas/", id = "key/1"))
        }
        runCurrent()
        return DefaultCollectionsInteractor(
            lists,
            sections,
            images,
            kept,
            keeper,
            FileUrlResolver(FilesConfig("api/v1/items/"), servers),
            changes,
            OpenedGridHolder(),
            session,
            NoEdits,
            NoEdits,
            NoEdits,
            NoEdits,
        )
    }

    @Test
    fun `the first page is there after a restart with every detail`() = runTest {
        interactor().loadPage(alex, null, 100)
        runCurrent()

        assertEquals(entries(2), interactor().kept(alex).first())
        assertEquals("http://nas/api/v1/items/i1/preview/small", interactor().previewUrl("i1"))
    }

    @Test
    fun `that a collection is hidden and its sections are kept as well`() = runTest {
        val hidden = CollectionEntry.Collection("h", "Memes", null, 23, listOf("i9"), 2, 4, isHidden = true)
        answer = ListPageResult.Loaded(listOf(hidden), null)
        interactor().loadPage(alex, null, 100)
        runCurrent()

        assertEquals(listOf<CollectionEntry>(hidden), interactor().kept(alex).first())
    }

    @Test
    fun `a list that an older version of the app kept is still read`() = runTest {
        val interactor = interactor()
        interactor.loadPage(alex, null, 100)
        runCurrent()
        val file = files.files.keys.single()
        files.files[file] = """[{"id":"m","name":"Mountains","imageCount":5,"newestImages":["i1"]}]"""

        val expected = CollectionEntry.Collection("m", "Mountains", null, 5, listOf("i1"))
        assertEquals(listOf<CollectionEntry>(expected), interactor().kept(alex).first())
    }

    @Test
    fun `later pages and failures leave what is kept`() = runTest {
        val interactor = interactor()
        interactor.loadPage(alex, null, 100)
        runCurrent()

        answer = ListPageResult.Loaded(entries(1), null)
        interactor.loadPage(alex, "next", 100)
        answer = ListPageResult.Failed(ListFailure.Unavailable)
        interactor.loadPage(alex, null, 100)
        runCurrent()

        assertEquals(entries(2), interactor.kept(alex).first())
    }

    @Test
    fun `not more than 100 collections are kept`() = runTest {
        answer = ListPageResult.Loaded(entries(120), null)
        val interactor = interactor()
        interactor.loadPage(alex, null, 100)
        runCurrent()

        assertEquals(entries(100), interactor.kept(alex).first())
    }

    @Test
    fun `a session that ended keeps the list and a sign-out deletes it`() = runTest {
        val interactor = interactor()
        interactor.loadPage(alex, null, 100)
        runCurrent()

        auth.authState.value = AuthState.Unauthenticated(alex.serverId, AuthState.Reason.SESSION_REVOKED, userId = alex.userId)
        runCurrent()
        assertEquals(entries(2), interactor.kept(alex).first())

        auth.authState.value = AuthState.Unauthenticated(alex.serverId, AuthState.Reason.SIGNED_OUT)
        runCurrent()
        assertEquals(emptyMap(), files.files)
        assertEquals(emptyList(), interactor.kept(alex).first())
    }

    @Test
    fun `an answer for the user before is not kept`() = runTest {
        val interactor = interactor()
        auth.authState.value = bea.signedIn()
        runCurrent()

        interactor.loadPage(alex, null, 100)
        runCurrent()

        assertEquals(emptyMap(), files.files)
    }

    /** Otherwise it would be back after a start without the server. */
    @Test
    fun `a deleted collection is not kept either`() = runTest {
        val interactor = interactor()
        interactor.loadPage(alex, null, 100)
        runCurrent()

        interactor.entry("c0")
        runCurrent()

        assertEquals(entries(2).filterNot { (it as? CollectionEntry.Collection)?.id == "c0" }, interactor().kept(alex).first())
    }

    /** MOB-LIB-12: neither in what is kept nor in an answer that is older than the change. */
    @Test
    fun `an image in the trash is no longer among the kept previews`() = runTest {
        val interactor = interactor()
        interactor.loadPage(alex, null, 100)
        runCurrent()
        changes.onRemoved(listOf("u1", "i1"))
        runCurrent()
        fun List<CollectionEntry>.previews() = flatMap { it.newestImages }
        assertEquals(listOf("u2", "i0"), interactor.kept(alex).first().previews())

        interactor.loadPage(alex, null, 50)
        runCurrent()
        assertEquals(listOf("u2", "i0"), interactor.kept(alex).first().previews())
    }

    /** MOB-LIB-6. */
    @Test
    fun `a deleted collection is noticed by its images or its entry and Unsorted cannot be deleted`() = runTest {
        val interactor = interactor()
        interactor.loadImages(ImageGrid.Unsorted, null, 50)
        interactor.entry(null)
        assertEquals(emptySet(), interactor.changes.value.gone)

        interactor.loadImages(ImageGrid.Collection("a"), null, 50)
        interactor.entry("b")

        assertEquals(setOf("a", "b"), interactor.changes.value.gone)
        assertEquals(listOf(ImageGrid.Unsorted, ImageGrid.Collection("a")), grids)
    }

    /** MOB-LIB-14. */
    @Test
    fun `a deleted section does not take its collection with it`() = runTest {
        val interactor = interactor()

        interactor.section("c", "s")
        assertEquals(setOf("s"), interactor.changes.value.gone)

        interactor.sections("c")
        assertEquals(setOf("s", "c"), interactor.changes.value.gone)
    }
}

private fun SessionOwner.signedIn() = AuthState.Authenticated(serverId, userId)

private class FakeLocalFiles : LocalFiles {
    val files = mutableMapOf<String, String>()
    override suspend fun read(folder: String, name: String) = files["$folder/$name"]
    override suspend fun write(folder: String, name: String, text: String) {
        files["$folder/$name"] = text
    }
    override suspend fun delete(folder: String, name: String) {
        files.remove("$folder/$name")
    }
    override suspend fun names(folder: String) = files.keys.filter { it.startsWith("$folder/") }.map { it.removePrefix("$folder/") }
}

private class FakeAuth(state: AuthState) : AuthManager {
    override val authState = MutableStateFlow(state)
    override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) = Unit
    override suspend fun signOut() = Unit
    override suspend fun forget(serverId: String) = Unit
}

/** Reading only. */
private object NoEdits : CollectionEditor, SectionEditor, EditActions, CompressActions {
    override suspend fun createSection(collectionId: String, name: String) = error("not used")
    override suspend fun renameSection(collectionId: String, id: String, base: String, name: String) = error("not used")
    override suspend fun checkSection(collectionId: String, id: String?, name: String) = error("not used")
    override suspend fun deleteSection(collectionId: String, id: String) = error("not used")
    override suspend fun restoreSection(collectionId: String, id: String) = error("not used")
    override suspend fun moveToSection(
        ids: List<String>,
        collection: NamedCollection,
        to: NamedSection?,
        from: String?,
        onProgress: (Int) -> Unit,
    ) = error("not used")
    override suspend fun moveToSections(
        collectionId: String,
        places: Map<String, String?>,
        from: String?,
        wasDone: Boolean,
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
    override suspend fun checkTrash(id: String) = error("not used")
    override suspend fun trashCollection(id: String, withImages: Boolean) = error("not used")
    override suspend fun setHidden(id: String, isHidden: Boolean) = error("not used")
    override suspend fun restoreCollection(id: String) = error("not used")
    override suspend fun addToCollection(id: String, images: Map<String, PlaceInCollection?>) = error("not used")
    override suspend fun removeFromCollection(id: String, images: List<String>) = error("not used")
    override val editNotice = MutableStateFlow<ShownNotice?>(null)
    override suspend fun setCollectionHidden(collection: NamedCollection, isHidden: Boolean, isEmpty: Boolean) = error("not used")
    override suspend fun moveCollectionToTrash(id: String, name: String, hidden: HiddenTrash?) = error("not used")
    override suspend fun moveImagesToTrash(ids: List<String>, inCollections: Int?, onProgress: (Int) -> Unit) = error("not used")
    override suspend fun addImages(ids: List<String>, collections: List<NamedCollection>, onProgress: (Int) -> Unit) = error("not used")
    override suspend fun takeOutImages(ids: List<String>, collection: NamedCollection, onProgress: (Int) -> Unit) = error("not used")
    override suspend fun addImages(id: String, images: Map<String, PlaceInCollection?>) = error("not used")
    override fun onNoticeAction(number: Long) = Unit
    override fun onNoticeSeen(number: Long) = Unit
}
