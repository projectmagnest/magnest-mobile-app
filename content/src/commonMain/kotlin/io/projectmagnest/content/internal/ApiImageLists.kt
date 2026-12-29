package io.projectmagnest.content.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.client.HttpClient
import io.projectmagnest.apiclient.apis.CollectionsApi
import io.projectmagnest.apiclient.apis.LibraryApi
import io.projectmagnest.apiclient.apis.SectionsApi
import io.projectmagnest.apiclient.infrastructure.HttpResponse
import io.projectmagnest.apiclient.models.GridImage
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ImageLists
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ServerImage
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.network.ApiClient
import io.projectmagnest.network.HttpStatus
import io.projectmagnest.network.apiErrorCode
import kotlinx.serialization.json.Json

/** `GET /api/v1/library/items`, `/library/unsorted/items`, `/collections/{id}/items` and
 * `/collections/{id}/sections/{id}/items`. Refusals: see [refusal]. */
@Inject
@ContributesBinding(AppScope::class)
class ApiImageLists internal constructor(private val api: ApiClient, private val changes: ContentChanges) : ImageLists {

    override suspend fun page(grid: ImageGrid, cursor: String?, size: Int): ListPageResult<ServerImage> {
        val mark = changes.mark()
        return api.exchange(onFailure = { ListPageResult.Failed(ListFailure.Unavailable) }) { server ->
            page(server.baseUrl, grid, cursor, size, api.json)
        }.also { result -> if (result is ListPageResult.Loaded) changes.onListed(result.items, grid, mark) }
    }
}

internal suspend fun HttpClient.page(
    baseUrl: String,
    grid: ImageGrid,
    cursor: String?,
    size: Int,
    json: Json,
): ListPageResult<ServerImage> {
    val answer = when (grid) {
        ImageGrid.Library -> LibraryApi(baseUrl, this).listLibrary(limit = size, after = cursor)
        ImageGrid.Unsorted -> LibraryApi(baseUrl, this).listUnsorted(limit = size, after = cursor)
        is ImageGrid.Collection -> CollectionsApi(baseUrl, this).listCollectionItems(grid.id, limit = size, after = cursor)
        is ImageGrid.OutsideSections ->
            CollectionsApi(baseUrl, this).listCollectionItems(grid.collectionId, outsideSections = true, limit = size, after = cursor)
        is ImageGrid.Section -> SectionsApi(baseUrl, this).listSectionItems(grid.collectionId, grid.id, limit = size, after = cursor)
    }
    if (!answer.success) return answer.refusal(cursor, json)
    return answer.body().let { page -> ListPageResult.Loaded(page.items.map { it.toDomain() }, page.nextCursor) }
}

/**
 * 400 `paging.cursor-invalid` → CursorExpired · 401 → SessionExpired · 403 `auth.scope-missing` → NotAllowed ·
 * 404 `content.collection-not-found` → Gone · 404 `content.section-not-found` → SectionGone · everything else → Unavailable.
 */
internal suspend fun HttpResponse<*>.refusal(cursor: String?, json: Json): ListPageResult<Nothing> {
    if (status == HttpStatus.UNAUTHORIZED) return ListPageResult.Failed(ListFailure.SessionExpired)
    val code = response.apiErrorCode(json)
    return when {
        cursor != null && code == CURSOR_INVALID -> ListPageResult.CursorExpired
        code == COLLECTION_NOT_FOUND -> ListPageResult.Failed(ListFailure.Gone)
        code == SECTION_NOT_FOUND -> ListPageResult.Failed(ListFailure.SectionGone)
        code == SCOPE_MISSING -> ListPageResult.Failed(ListFailure.NotAllowed)
        else -> ListPageResult.Failed(ListFailure.Unavailable)
            .also { Reporter.error("GET a list → $status $code", where = "ContentLists") }
    }
}

private const val CURSOR_INVALID = "paging.cursor-invalid"
internal const val COLLECTION_NOT_FOUND = "content.collection-not-found"
internal const val SECTION_NOT_FOUND = "content.section-not-found"
internal const val SCOPE_MISSING = "auth.scope-missing"

internal fun GridImage.toDomain() = ServerImage(
    id = id,
    width = width,
    height = height,
    savedAt = savedAt,
    title = title?.takeIf { it.isNotBlank() },
    animatedFormat = if (animated) format.value.uppercase() else null,
)
