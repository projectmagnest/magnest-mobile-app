package io.projectmagnest.content.internal

import io.projectmagnest.content.CompressionSettings
import io.projectmagnest.content.CompressionDetails
import io.projectmagnest.apiclient.models.ImageStorage
import io.projectmagnest.apiclient.models.StoredAs
import io.projectmagnest.content.ScreenshotOf
import io.projectmagnest.content.StoredFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.client.statement.HttpResponse
import io.projectmagnest.apiclient.models.GridContext
import io.projectmagnest.apiclient.models.ItemDetail
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.GridPlace
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageDetailsSource
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NamedSection
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.network.ApiClient
import io.projectmagnest.network.HttpStatus
import io.projectmagnest.network.apiErrorCode
import io.projectmagnest.network.decode
import io.projectmagnest.network.endpoint
import io.ktor.client.request.parameter
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json

/**
 * `GET /api/v1/items/{id}`, written by hand: the generated class does not compile (PRJ-NET-01).
 *
 * 401 → SessionExpired · 403 `auth.scope-missing` → NotAllowed · 404 `content.item-not-found` → Gone ·
 * 404 `content.collection-not-found` and `content.section-not-found` → once more without the grid · everything else → Unavailable.
 */
@Inject
@ContributesBinding(AppScope::class)
class ApiImageDetails internal constructor(private val api: ApiClient, private val changes: ContentChanges) : ImageDetailsSource {

    override suspend fun details(id: String, grid: ImageGrid?): ImageDetailsResult {
        val mark = changes.mark()
        val result = request(id, grid) ?: request(id, null) ?: ImageDetailsResult.Failed(ListFailure.Unavailable)
        when (result) {
            is ImageDetailsResult.Loaded -> changes.onListed(listOf(result.details.image), result.details.place?.let { grid }, mark)
            is ImageDetailsResult.Failed -> if (result.failure == ListFailure.Gone) changes.onGone(id)
        }
        return result
    }

    /** `null` when the grid does not exist. */
    private suspend fun request(id: String, grid: ImageGrid?): ImageDetailsResult? = api.call(
        request = {
            endpoint("api", "v1", "items", id)
            grid.toParameters().forEach { (name, value) -> parameter(name, value) }
        },
        onFailure = { ImageDetailsResult.Failed(ListFailure.Unavailable) },
    ) { it.toDetails(api.json) }
}

internal fun ImageGrid?.toParameters(): Map<String, String> = when (this) {
    null -> emptyMap()
    ImageGrid.Library -> mapOf("in" to GridContext.LIBRARY.value)
    ImageGrid.Unsorted -> mapOf("in" to GridContext.UNSORTED.value)
    is ImageGrid.Collection -> mapOf("in" to GridContext.COLLECTION.value, "collectionId" to id)
    is ImageGrid.OutsideSections -> mapOf("in" to GridContext.OUTSIDE_SECTIONS.value, "collectionId" to collectionId)
    is ImageGrid.Section -> mapOf("in" to GridContext.SECTION.value, "collectionId" to collectionId, "sectionId" to id)
}

internal suspend fun HttpResponse.toDetails(json: Json): ImageDetailsResult? {
    if (status.isSuccess()) return ImageDetailsResult.Loaded(decode<ItemDetail>(json).toDomain())
    if (status.value == HttpStatus.UNAUTHORIZED) return ImageDetailsResult.Failed(ListFailure.SessionExpired)
    return when (val code = apiErrorCode(json)) {
        COLLECTION_NOT_FOUND, SECTION_NOT_FOUND -> null
        ITEM_NOT_FOUND -> ImageDetailsResult.Failed(ListFailure.Gone)
        SCOPE_MISSING -> ImageDetailsResult.Failed(ListFailure.NotAllowed)
        else -> ImageDetailsResult.Failed(ListFailure.Unavailable)
            .also { Reporter.error("GET an image → ${status.value} $code", where = "ImageDetails") }
    }
}

internal const val ITEM_NOT_FOUND = "content.item-not-found"

internal fun ItemDetail.toDomain() = ImageDetails(
    image = image.toDomain(),
    file = StoredFile(image.format.value, propertySize),
    fileName = fileName,
    isCompressed = storage.storedAs == StoredAs.COMPRESSED,
    compression = if (storage.storedAs == StoredAs.COMPRESSED) storage.toCompression() else null,
    canCompress = storage.canCompress,
    isCompressingSuggested = storage.suggestCompress,
    description = description?.takeIf { it.isNotBlank() },
    sourceUrl = sourceUrl?.takeIf { it.isNotBlank() },
    screenshot = if (screenshot) ScreenshotOf(screenshotApp) else null,
    collections = collections.associate { it.id to it.name },
    sections = collections.mapNotNull { of -> of.section?.let { of.id to NamedSection(it.id, it.name) } }.toMap(),
    previousId = previousId,
    nextId = nextId,
    place = position?.let { number -> count?.let { GridPlace(number.toInt(), it.toInt()) } },
)

private fun ImageStorage.toCompression() = CompressionDetails(
    settings = maxSide?.let { side -> quality?.let { CompressionSettings(side, it) } },
    originalWidth = originalWidth,
    originalHeight = originalHeight,
    originalSize = originalSize,
)
