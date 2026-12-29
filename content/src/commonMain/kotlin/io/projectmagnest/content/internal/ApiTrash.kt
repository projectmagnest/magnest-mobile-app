package io.projectmagnest.content.internal

import kotlinx.serialization.json.Json
import io.projectmagnest.network.server.Server
import io.ktor.client.HttpClient
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.projectmagnest.apiclient.apis.TrashApi
import io.projectmagnest.apiclient.models.ItemIds
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.TrashLists
import io.projectmagnest.content.TrashSummary
import io.projectmagnest.content.TrashedCollection
import io.projectmagnest.content.TrashedImage
import io.projectmagnest.content.TrashedImageDetails
import io.projectmagnest.content.TrashedImageResult
import io.projectmagnest.network.ApiClient
import io.projectmagnest.network.endpoint
import kotlin.time.Duration.Companion.minutes

/** The requests that delete for good, one function each and no decisions: those are made by [TrashEditor]. */
interface TrashCalls {
    suspend fun deleteImages(ids: List<String>): EditAnswer<Unit>
    suspend fun deleteCollection(id: String): EditAnswer<Unit>
    suspend fun empty(): EditAnswer<Unit>
}

/** `GET /api/v1/trash` and what lies below it. Refusals: see [refusal] and [toEditAnswer]. */
@Inject
@ContributesBinding(AppScope::class, binding = binding<TrashLists>())
@ContributesBinding(AppScope::class, binding = binding<TrashCalls>())
class ApiTrash internal constructor(private val api: ApiClient, private val changes: ContentChanges) : TrashLists, TrashCalls {

    override suspend fun summary(): TrashSummary? = api.exchange(onFailure = { null }) { trashSummary(it.baseUrl) }

    override suspend fun images(cursor: String?, size: Int): ListPageResult<TrashedImage> =
        listed({ it.image.id }) { server -> trashedImages(server.baseUrl, cursor, size, api.json) }

    override suspend fun collections(cursor: String?, size: Int): ListPageResult<TrashedCollection> =
        listed({ it.id }) { server -> trashedCollections(server.baseUrl, cursor, size, api.json) }

    override suspend fun image(id: String): TrashedImageResult =
        api.exchange(onFailure = { TrashedImageResult.Failed(ListFailure.Unavailable) }) { server ->
            trashedImage(server.baseUrl, id, api.json)
        }

    private suspend fun <T> listed(id: (T) -> String, load: suspend HttpClient.(Server) -> ListPageResult<T>): ListPageResult<T> {
        val mark = changes.mark()
        val result = api.exchange(onFailure = { ListPageResult.Failed(ListFailure.Unavailable) }, load)
        if (result is ListPageResult.Loaded) changes.onListedInTrash(result.items.map(id), mark)
        return result
    }

    override suspend fun deleteImages(ids: List<String>) = change {
        method = HttpMethod.Post
        endpoint("api", "v1", "trash", "items", "deletion")
        contentType(ContentType.Application.Json)
        setBody(ItemIds(ids))
    }

    override suspend fun deleteCollection(id: String) = change {
        method = HttpMethod.Delete
        endpoint("api", "v1", "trash", "collections", id)
    }

    override suspend fun empty() = change {
        method = HttpMethod.Post
        endpoint("api", "v1", "trash", "emptying")
        // The server removes every file before it answers.
        timeout { socketTimeoutMillis = EMPTYING.inWholeMilliseconds }
    }

    private suspend fun change(request: HttpRequestBuilder.() -> Unit): EditAnswer<Unit> =
        api.call(request, onFailure = { EditAnswer.Lost }) { it.toEditAnswer(api.json) { } }

    private companion object {
        val EMPTYING = 2.minutes
    }
}

internal suspend fun HttpClient.trashSummary(baseUrl: String): TrashSummary? {
    val answer = TrashApi(baseUrl, this).getTrashSummary()
    return if (answer.success) answer.body().let { TrashSummary(it.days, it.images.toCount(), it.collections.toCount()) } else null
}

internal suspend fun HttpClient.trashedImages(baseUrl: String, cursor: String?, size: Int, json: Json): ListPageResult<TrashedImage> {
    val answer = TrashApi(baseUrl, this).listTrashedImages(limit = size, after = cursor)
    if (!answer.success) return answer.refusal(cursor, json)
    val page = answer.body()
    return ListPageResult.Loaded(page.items.map { TrashedImage(it.image.toDomain(), it.deletedAt, it.purgeAt) }, page.nextCursor)
}

internal suspend fun HttpClient.trashedCollections(
    baseUrl: String,
    cursor: String?,
    size: Int,
    json: Json,
): ListPageResult<TrashedCollection> {
    val answer = TrashApi(baseUrl, this).listTrashedCollections(limit = size, after = cursor)
    if (!answer.success) return answer.refusal(cursor, json)
    val page = answer.body()
    val collections = page.items.map { entry ->
        val newest = entry.newestImages.take(CollectionEntry.PREVIEWS).map { it.id }
        TrashedCollection(
            entry.id,
            entry.name,
            entry.imageCount.toCount(),
            newest,
            entry.deletedAt,
            entry.purgeAt,
            isHidden = entry.hidden == true,
            imagesTrashedWithIt = entry.imagesTrashedWithIt?.toCount() ?: 0,
        )
    }
    return ListPageResult.Loaded(collections, page.nextCursor)
}

internal suspend fun HttpClient.trashedImage(baseUrl: String, id: String, json: Json): TrashedImageResult {
    val answer = TrashApi(baseUrl, this).getTrashedImage(id)
    if (!answer.success) {
        val refused = answer.response.toEditAnswer(json) { } as? EditAnswer.Refused
        return TrashedImageResult.Failed(refused?.failure ?: ListFailure.Unavailable)
    }
    val body = answer.body()
    val trashed = TrashedImage(body.image.toDomain(), body.deletedAt, body.purgeAt)
    return TrashedImageResult.Loaded(
        TrashedImageDetails(trashed, body.propertySize, body.collections.map { NamedCollection(it.id, it.name) }),
    )
}

private fun Long.toCount() = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
