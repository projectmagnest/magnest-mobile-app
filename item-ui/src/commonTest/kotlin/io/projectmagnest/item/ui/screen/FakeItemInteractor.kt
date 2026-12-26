package io.projectmagnest.item.ui.screen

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
            collections = mapOf("c" to "Mountains"),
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

    override suspend fun restore(ids: List<String>): ListFailure? = null.also { restored += ids }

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
