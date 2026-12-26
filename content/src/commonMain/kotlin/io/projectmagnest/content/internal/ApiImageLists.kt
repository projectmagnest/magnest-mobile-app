package io.projectmagnest.content.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.client.HttpClient
import io.projectmagnest.apiclient.apis.CollectionsApi
import io.projectmagnest.apiclient.apis.LibraryApi
import io.projectmagnest.apiclient.models.GridImage
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ImageLists
import io.projectmagnest.content.ImagePageResult
import io.projectmagnest.content.ServerImage
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.network.ApiClient
import io.projectmagnest.network.HttpStatus
import io.projectmagnest.network.apiErrorCode
import kotlinx.serialization.json.Json

/**
 * `GET /api/v1/library/items`, `/library/unsorted/items` and `/collections/{id}/items`: 2xx → Loaded · 400 `paging.cursor-invalid` →
 * CursorExpired · 401 → SessionExpired · 403 `auth.scope-missing` → NotAllowed · 404 `content.collection-not-found` → GridGone ·
 * everything else → Unavailable.
 */
@Inject
@ContributesBinding(AppScope::class)
class ApiImageLists internal constructor(private val api: ApiClient) : ImageLists {

    override suspend fun page(grid: ImageGrid, cursor: String?, size: Int): ImagePageResult =
        api.exchange(onFailure = { ImagePageResult.Unavailable }) { server -> page(server.baseUrl, grid, cursor, size, api.json) }
}

internal suspend fun HttpClient.page(baseUrl: String, grid: ImageGrid, cursor: String?, size: Int, json: Json): ImagePageResult {
    val answer = when (grid) {
        ImageGrid.Library -> LibraryApi(baseUrl, this).listLibrary(limit = size, after = cursor)
        ImageGrid.Unsorted -> LibraryApi(baseUrl, this).listUnsorted(limit = size, after = cursor)
        is ImageGrid.Collection -> CollectionsApi(baseUrl, this).listCollectionItems(grid.id, limit = size, after = cursor)
    }
    if (answer.success) return answer.body().let { page -> ImagePageResult.Loaded(page.items.map { it.toDomain() }, page.nextCursor) }
    if (answer.status == HttpStatus.UNAUTHORIZED) return ImagePageResult.SessionExpired
    val code = answer.response.apiErrorCode(json)
    return when {
        cursor != null && code == CURSOR_INVALID -> ImagePageResult.CursorExpired
        code == COLLECTION_NOT_FOUND -> ImagePageResult.GridGone
        code == SCOPE_MISSING -> ImagePageResult.NotAllowed
        else ->
            ImagePageResult.Unavailable
                .also { Reporter.error("GET a list of images → ${answer.status} $code", where = "ApiImageLists") }
    }
}

private const val CURSOR_INVALID = "paging.cursor-invalid"
private const val COLLECTION_NOT_FOUND = "content.collection-not-found"
private const val SCOPE_MISSING = "auth.scope-missing"

internal fun GridImage.toDomain() = ServerImage(
    id = id,
    width = width,
    height = height,
    savedAt = savedAt,
    title = title?.takeIf { it.isNotBlank() },
    animatedFormat = if (animated) format.value.uppercase() else null,
)
