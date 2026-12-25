package io.projectmagnest.library.domain.network

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.serialization.json.Json
import io.projectmagnest.apiclient.apis.LibraryApi
import io.projectmagnest.apiclient.models.GridImage
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.library.domain.LibraryImage
import io.projectmagnest.library.domain.LibraryPageResult
import io.projectmagnest.network.ApiClient
import io.projectmagnest.network.HttpStatus
import io.projectmagnest.network.apiErrorCode

interface LibraryService {
    suspend fun page(cursor: String?, size: Int): LibraryPageResult
}

/**
 * `GET /api/v1/library/items`: 2xx → Loaded · 400 `paging.cursor-invalid` → CursorExpired · 401 → SessionExpired · everything else, a
 * missing permission (403) included → Unavailable.
 */
@Inject
@ContributesBinding(AppScope::class)
class ApiLibraryService internal constructor(private val api: ApiClient) : LibraryService {

    override suspend fun page(cursor: String?, size: Int): LibraryPageResult =
        api.exchange(onFailure = {
            LibraryPageResult.Unavailable
        }) { server -> LibraryApi(server.baseUrl, this).page(cursor, size, api.json) }
}

internal suspend fun LibraryApi.page(cursor: String?, size: Int, json: Json): LibraryPageResult {
    val answer = listLibrary(limit = size, after = cursor)
    return when {
        answer.success -> answer.body().let { page -> LibraryPageResult.Loaded(page.items.map { it.toDomain() }, page.nextCursor) }
        answer.status == HttpStatus.UNAUTHORIZED -> LibraryPageResult.SessionExpired
        cursor != null && answer.response.apiErrorCode(json) == CURSOR_INVALID -> LibraryPageResult.CursorExpired
        else -> LibraryPageResult.Unavailable.also { Reporter.error("GET library/items → ${answer.status}", where = "LibraryService") }
    }
}

private const val CURSOR_INVALID = "paging.cursor-invalid"

internal fun GridImage.toDomain() = LibraryImage(
    id = id,
    width = width,
    height = height,
    savedAt = savedAt,
    title = title?.takeIf { it.isNotBlank() },
    animatedFormat = if (animated) format.value.uppercase() else null,
)
