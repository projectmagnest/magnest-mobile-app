package io.projectmagnest.item.ui.screen

import io.projectmagnest.content.HiddenTrash
import io.projectmagnest.content.PlaceInCollection
import io.projectmagnest.content.RunningCompression
import io.projectmagnest.content.CompressionSettings
import io.projectmagnest.content.CompressionEstimate
import io.projectmagnest.content.EstimateResult
import io.projectmagnest.content.EditNotice
import io.projectmagnest.content.ShownNotice
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.content.RemoveImagesResult
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.SaveSectionResult
import io.projectmagnest.content.Section
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.content.ChangedContent
import kotlinx.coroutines.CompletableDeferred
import io.projectmagnest.item.domain.export.SharedImage
import io.projectmagnest.item.domain.export.SaveFormat
import io.projectmagnest.item.domain.export.ExportImage
import io.projectmagnest.item.domain.export.ExportNotice
import kotlinx.io.files.Path
import io.projectmagnest.content.StoredImageResult
import io.projectmagnest.content.StoredFile
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.GridPlace
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ImageTexts
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.SaveTextsResult
import io.projectmagnest.content.OpenedGrid
import io.projectmagnest.content.ServerContact
import io.projectmagnest.content.ServerImage
import io.projectmagnest.item.domain.ItemInteractor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Instant

internal fun image(id: String) = ServerImage(id, 400, 300, Instant.fromEpochSeconds(1_000_000), title = "Title $id")

/** A server with one grid. It answers at once. */
internal class FakeItemInteractor : ItemInteractor {

    override val source = MutableStateFlow<ContentSource?>(ContentSource(SessionOwner("s1", "alex"), "http://home/"))
    override val contact = MutableStateFlow(ServerContact(times = 1))
    override val canEdit = MutableStateFlow(true)
    override val knowsSections = MutableStateFlow(true)
    override val changes = MutableStateFlow(ChangedContent())
    var opened: OpenedGrid? = null
    var searches = 0

    /** The grid as it is on the server. */
    var onServer = (1..48).map { "i$it" }

    /** Images that exist, but not in the grid. */
    var elsewhere = emptySet<String>()
    var failure: ListFailure? = null
    val asked = mutableListOf<Pair<String, ImageGrid?>>()

    override fun findServer() {
        searches++
    }

    override fun takeOpened(grid: ImageGrid, imageId: String) = opened?.takeIf { it.grid == grid }.also { opened = null }

    override suspend fun details(imageId: String, grid: ImageGrid?): ImageDetailsResult {
        asked += imageId to grid
        failure?.let { return ImageDetailsResult.Failed(it) }
        val index = onServer.indexOf(imageId)
        if (index < 0 && imageId !in elsewhere) {
            changes.update { it.copy(gone = it.gone + imageId) }
            return ImageDetailsResult.Failed(ListFailure.Gone)
        }
        val details = ImageDetails(
            images[imageId] ?: image(imageId),
            StoredFile("jpeg", 9),
            collections = memberships,
        ).let(change)
        if (index < 0 || grid == null) return ImageDetailsResult.Loaded(details)
        return ImageDetailsResult.Loaded(
            details.copy(
                previousId = onServer.getOrNull(index - 1),
                nextId = onServer.getOrNull(index + 1),
                place = GridPlace(index + 1, onServer.size),
            ),
        )
    }

    /** The collections every image is in, their names by their ids. */
    var memberships = mapOf("c" to "Mountains")
    var names: List<NamedCollection>? = listOf(NamedCollection("c", "Mountains"), NamedCollection("s", "Night skies"))

    /** Changes, answered by the test. */
    val additions = mutableListOf<Triple<String, Map<String, PlaceInCollection?>, CompletableDeferred<EditFailure?>>>()
    val removals = mutableListOf<Pair<String, CompletableDeferred<RemoveImagesResult>>>()
    val creations = mutableListOf<Pair<String, CompletableDeferred<SaveCollectionResult>>>()

    var namesGate = CompletableDeferred(Unit)
    override suspend fun collectionNames(): List<NamedCollection>? {
        namesGate.await()
        return names
    }
    override suspend fun addToCollection(id: String, images: Map<String, PlaceInCollection?>) =
        CompletableDeferred<EditFailure?>().also { additions += Triple(id, images, it) }.await()
    override suspend fun removeFromCollection(id: String, images: List<String>) =
        CompletableDeferred<RemoveImagesResult>().also { removals += id to it }.await()
    override suspend fun createCollection(texts: CollectionTexts) =
        CompletableDeferred<SaveCollectionResult>().also { creations += texts.name to it }.await()
    override suspend fun saveCollection(id: String, base: CollectionTexts, mine: CollectionTexts) = error("not used")
    override suspend fun checkCollection(id: String?, mine: CollectionTexts) = error("not used")
    override suspend fun checkTrash(id: String) = error("not used")
    override suspend fun trashCollection(id: String, withImages: Boolean) = error("not used")
    override suspend fun setHidden(id: String, isHidden: Boolean) = error("not used")
    override suspend fun restoreCollection(id: String) = error("not used")

    var change: (ImageDetails) -> ImageDetails = { it }

    /** Images with something special. */
    var images = emptyMap<String, ServerImage>()
    var storedFailure: ListFailure? = null
    val filesAsked = mutableListOf<Pair<String, StoredFile?>>()

    override suspend fun stored(imageId: String, file: StoredFile?): StoredImageResult {
        filesAsked += imageId to file
        val failure = storedFailure ?: ListFailure.Unavailable.takeIf { file == null }
        return failure?.let { StoredImageResult.Failed(it) } ?: StoredImageResult.Ready(Path("/stored/$imageId"))
    }

    /** What the server makes of texts, answered by the test. */
    val saves = mutableListOf<Triple<ImageTexts, ImageTexts, CompletableDeferred<SaveTextsResult>>>()
    val checks = mutableListOf<CompletableDeferred<SaveTextsResult>>()
    val restored = mutableListOf<String>()

    override suspend fun saveTexts(id: String, base: ImageTexts, mine: ImageTexts): SaveTextsResult =
        CompletableDeferred<SaveTextsResult>().also { saves += Triple(base, mine, it) }.await()

    override suspend fun checkTexts(id: String, mine: ImageTexts) = CompletableDeferred<SaveTextsResult>().also { checks += it }.await()

    override suspend fun restore(ids: List<String>): EditFailure? = null.also { restored += ids }
    override suspend fun trash(ids: List<String>) = error("not used")
    override suspend fun isInTrash(id: String) = error("not used")

    var estimate: EstimateResult = EstimateResult.Loaded(CompressionEstimate(1, 0, 0, 2_900_000, 0, CompressionSettings(1024, 95)))
    override suspend fun estimateCompression(ids: List<String>) = estimate

    override val running = MutableStateFlow<RunningCompression?>(null)
    override suspend fun compressImages(ids: List<String>, originals: Int, onProgress: (Int) -> Unit) = error("not used")

    /** Compressing and "Keep original", answered by the test. */
    val compressed = mutableListOf<Pair<String, CompletableDeferred<Boolean>>>()
    val keeps = mutableListOf<Pair<String, CompletableDeferred<EditFailure?>>>()
    override suspend fun compressImage(id: String) = CompletableDeferred<Boolean>().also { compressed += id to it }.await()
    override suspend fun keepOriginal(id: String) = CompletableDeferred<EditFailure?>().also { keeps += id to it }.await()

    /** Images on their way to the trash with the number of their collections, answered by the test. */
    val trashed = mutableListOf<Triple<List<String>, Int, CompletableDeferred<Set<String>>>>()
    override val editNotice = MutableStateFlow<ShownNotice?>(null)
    override suspend fun moveImagesToTrash(ids: List<String>, inCollections: Int?, onProgress: (Int) -> Unit) =
        CompletableDeferred<Set<String>>().also { trashed += Triple(ids, requireNotNull(inCollections), it) }.await()
    override suspend fun addImages(ids: List<String>, collections: List<NamedCollection>, onProgress: (Int) -> Unit) = error("not used")
    override suspend fun takeOutImages(ids: List<String>, collection: NamedCollection, onProgress: (Int) -> Unit) = error("not used")
    override suspend fun addImages(id: String, images: Map<String, PlaceInCollection?>) = error("not used")
    override suspend fun countInCollections(ids: List<String>) = error("not used")

    /** Images on their way to a section: which, to where, from where; answered by the test. */
    val moves = mutableListOf<MoveAsked>()
    override suspend fun moveToSection(
        ids: List<String>,
        collection: NamedCollection,
        to: NamedSection?,
        from: String?,
        onProgress: (Int) -> Unit,
    ) = MoveAsked(ids, collection, to, from).also { moves += it }.answer.await()

    override suspend fun moveToSections(collectionId: String, places: Map<String, String?>, from: String?, wasDone: Boolean) = error(
        "not used",
    )
    override suspend fun renameSection(collectionId: String, id: String, base: String, name: String) = error("not used")
    override suspend fun checkSection(collectionId: String, id: String?, name: String) = error("not used")
    override suspend fun deleteSection(collectionId: String, id: String) = error("not used")
    override suspend fun restoreSection(collectionId: String, id: String) = error("not used")
    override suspend fun createSection(collectionId: String, name: String) =
        SaveSectionResult.Saved(Section("new", collectionId, name, 0, null))

    var sections: SectionsResult = SectionsResult.Loaded(listOf(Section("p", "c", "Peaks", 14, null), Section("l", "c", "Lakes", 3, null)))
    override suspend fun sections(collectionId: String) = sections

    override suspend fun removeSection(collectionId: String, section: NamedSection) = error("not used")
    override suspend fun setCollectionHidden(collection: NamedCollection, isHidden: Boolean, isEmpty: Boolean) = error("not used")
    override suspend fun moveCollectionToTrash(id: String, name: String, hidden: HiddenTrash?) = error("not used")
    override fun onNoticeAction(number: Long) = Unit
    override fun onNoticeSeen(number: Long) = Unit

    /** The server did it, and every screen learns of it before the answer is there. */
    fun trashNow(id: String) {
        val inCollections = trashed.last().second
        onServer = onServer - id
        changes.update { it.copy(gone = it.gone + id) }
        editNotice.value = ShownNotice(trashed.size * 2L, EditNotice.ImagesTrashed(listOf(id), inCollections))
        trashed.last().third.complete(setOf(id))
    }

    fun undo(id: String, before: String?) {
        onServer = if (before == null) onServer + id else onServer.flatMap { if (it == before) listOf(id, it) else listOf(it) }
        changes.update { it.copy(gone = it.gone - id) }
        editNotice.value = ShownNotice(trashed.size * 2L + 1, EditNotice.ImagesRestored(listOf(id)))
    }

    override val notice = MutableStateFlow<ExportNotice?>(null)
    override fun dismissNotice() = Unit
    val exported = mutableListOf<Pair<ExportImage, SaveFormat?>>()

    /** Completed by the test when the file is there. */
    var sharing = CompletableDeferred<SharedImage?>()

    override suspend fun share(image: ExportImage): SharedImage? {
        exported += image to null
        return sharing.await()
    }

    override fun save(image: ExportImage, format: SaveFormat) {
        exported += image to format
    }

    override fun smallUrl(imageId: String) = source.value?.let { "${it.address}$imageId/small" }
    override fun mediumUrl(imageId: String) = source.value?.let { "${it.address}$imageId/medium" }
}

internal class MoveAsked(val ids: List<String>, val collection: NamedCollection, val to: NamedSection?, val from: String?) {
    val answer = CompletableDeferred<Set<String>>()
}
