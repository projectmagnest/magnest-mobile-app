package io.projectmagnest.library.ui.screen

import io.projectmagnest.content.HiddenTrash
import kotlinx.coroutines.flow.combine
import io.projectmagnest.library.domain.KeptImagesOfLibrary
import io.projectmagnest.content.PlaceInCollection
import io.projectmagnest.content.RunningCompression
import io.projectmagnest.content.ShownNotice
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.ChangedContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.content.ServerImage
import io.projectmagnest.library.domain.LibraryInteractor
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ServerContact
import kotlin.time.Instant

/** Image 0 is the newest. */
internal fun image(number: Int) = ServerImage("i$number", 400, 300, Instant.fromEpochSeconds(1_000_000L - number))

internal val Alex = ContentSource(SessionOwner("s1", "alex"), "http://home/")

/** Every load waits until the test answers it. */
internal class FakeLibraryInteractor : LibraryInteractor {

    override val source = MutableStateFlow<ContentSource?>(Alex)
    val keptImages = MutableStateFlow(emptyList<ServerImage>())
    val isInDoubt = MutableStateFlow(false)
    val loads = mutableListOf<Pair<String?, CompletableDeferred<ListPageResult<ServerImage>>>>()

    override val contact = MutableStateFlow(ServerContact(times = 1))
    override val canEdit = MutableStateFlow(true)
    override val knowsSections = MutableStateFlow(true)
    override val openUploads = MutableStateFlow(0)
    override val changes = MutableStateFlow(ChangedContent())
    var searches = 0
    override fun findServer() {
        searches++
    }

    fun lose() {
        contact.value = contact.value.copy(isLost = true)
    }

    fun reach() {
        contact.value = ServerContact(contact.value.times + 1)
    }

    override fun kept(owner: SessionOwner) =
        combine(keptImages, isInDoubt) { images, isInDoubt -> KeptImagesOfLibrary(if (isInDoubt) emptyList() else images, isInDoubt) }

    override suspend fun loadPage(cursor: String?, size: Int): ListPageResult<ServerImage> {
        val answer = CompletableDeferred<ListPageResult<ServerImage>>()
        loads += cursor to answer
        return answer.await()
    }

    override fun previewUrl(imageId: String) = source.value?.let { "${it.address}$imageId" }

    var opened = emptyList<ServerImage>()
    override fun onOpen(images: List<ServerImage>) {
        opened = images
    }

    fun answer(result: ListPageResult<ServerImage>) = loads.last().second.complete(result)

    fun answer(numbers: IntRange, next: String?) = answer(ListPageResult.Loaded(numbers.map(::image), next))

    /** Images on their way to the trash, answered by the test. */
    val trashed = mutableListOf<Pair<List<String>, CompletableDeferred<Set<String>>>>()
    override suspend fun moveImagesToTrash(ids: List<String>, inCollections: Int?, onProgress: (Int) -> Unit) =
        CompletableDeferred<Set<String>>().also { trashed += ids to it }.await()
    override suspend fun addImages(ids: List<String>, collections: List<NamedCollection>, onProgress: (Int) -> Unit) = error("not used")
    override suspend fun takeOutImages(ids: List<String>, collection: NamedCollection, onProgress: (Int) -> Unit) = error("not used")
    override suspend fun addImages(id: String, images: Map<String, PlaceInCollection?>) = error("not used")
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
    override suspend fun moveToSection(
        ids: List<String>,
        collection: NamedCollection,
        to: NamedSection?,
        from: String?,
        onProgress: (Int) -> Unit,
    ) = error("not used")
    override suspend fun removeSection(collectionId: String, section: NamedSection) = error("not used")
    override suspend fun setCollectionHidden(collection: NamedCollection, isHidden: Boolean, isEmpty: Boolean) = error("not used")
    override suspend fun moveCollectionToTrash(id: String, name: String, hidden: HiddenTrash?) = error("not used")
    override val editNotice = MutableStateFlow<ShownNotice?>(null)
    override val running = MutableStateFlow<RunningCompression?>(null)
    override suspend fun estimateCompression(ids: List<String>) = error("not used")
    override suspend fun compressImage(id: String) = error("not used")
    override suspend fun compressImages(ids: List<String>, originals: Int, onProgress: (Int) -> Unit) = error("not used")
    override fun onNoticeAction(number: Long) = Unit
    override fun onNoticeSeen(number: Long) = Unit
}
