package io.projectmagnest.content.internal

import io.projectmagnest.content.LibraryDoubt
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.client.HttpClient
import io.projectmagnest.apiclient.apis.CollectionsApi
import io.projectmagnest.apiclient.apis.LibraryApi
import io.projectmagnest.apiclient.models.Collection
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.CollectionLists
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.network.ApiClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json

/** `GET /api/v1/collections`; for the first page also `/library/counts` and `/library/unsorted/items`. Refusals: see [refusal]. */
@Inject
@ContributesBinding(AppScope::class)
class ApiCollectionLists internal constructor(
    private val api: ApiClient,
    private val changes: ContentChanges,
    private val doubt: LibraryDoubt,
) : CollectionLists {

    override suspend fun page(cursor: String?, size: Int): ListPageResult<CollectionEntry> {
        val mark = changes.mark()
        return api.exchange(onFailure = { ListPageResult.Failed(ListFailure.Unavailable) }) { server ->
            collections(server.baseUrl, cursor, size, api.json)
        }.also { result ->
            if (result is ListPageResult.Loaded) {
                val collections = result.items.filterIsInstance<CollectionEntry.Collection>()
                changes.onListed(collections.map { it.id }, mark)
                doubt.onListed(hasHidden = collections.any { it.isHidden })
            }
        }
    }

    override suspend fun entry(id: String?): CollectionEntryResult =
        api.exchange(onFailure = { CollectionEntryResult.Failed(ListFailure.Unavailable) }) { server ->
            if (id == null) {
                when (val result = unsorted(server.baseUrl, api.json)) {
                    is ListPageResult.Loaded -> CollectionEntryResult.Loaded(result.items.single())
                    is ListPageResult.Failed -> CollectionEntryResult.Failed(result.failure)
                    ListPageResult.CursorExpired -> CollectionEntryResult.Failed(ListFailure.Unavailable)
                }
            } else {
                collection(server.baseUrl, id, api.json)
            }
        }.also { result ->
            val collection = (result as? CollectionEntryResult.Loaded)?.entry as? CollectionEntry.Collection
            doubt.onListed(hasHidden = collection?.isHidden == true)
        }
}

/** `GET /api/v1/collections/{id}`. */
internal suspend fun HttpClient.collection(baseUrl: String, id: String, json: Json): CollectionEntryResult {
    val answer = CollectionsApi(baseUrl, this).getCollection(id)
    if (answer.success) return CollectionEntryResult.Loaded(answer.body().toDomain())
    val refusal = answer.refusal(null, json) as? ListPageResult.Failed
    return CollectionEntryResult.Failed(refusal?.failure ?: ListFailure.Unavailable)
}

/** The first page is complete or fails as a whole: a list without Unsorted would look as if it were empty. */
internal suspend fun HttpClient.collections(baseUrl: String, cursor: String?, size: Int, json: Json): ListPageResult<CollectionEntry> =
    coroutineScope {
        val unsorted = if (cursor == null) async { unsorted(baseUrl, json) } else null
        val answer = CollectionsApi(baseUrl, this@collections).listCollections(limit = size, after = cursor)
        if (!answer.success) return@coroutineScope answer.refusal(cursor, json).also { unsorted?.cancel() }
        val page = answer.body()
        val collections = page.items.map { it.toDomain() }
        when (val first = unsorted?.await()) {
            null -> ListPageResult.Loaded(collections, page.nextCursor)
            is ListPageResult.Loaded -> ListPageResult.Loaded(first.items + collections, page.nextCursor)
            is ListPageResult.Failed -> first
            ListPageResult.CursorExpired -> ListPageResult.Failed(ListFailure.Unavailable)
        }
    }

private suspend fun HttpClient.unsorted(baseUrl: String, json: Json): ListPageResult<CollectionEntry> = coroutineScope {
    val api = LibraryApi(baseUrl, this@unsorted)
    val newest = async { api.listUnsorted(limit = CollectionEntry.PREVIEWS) }
    val counts = api.countLibrary()
    val images = newest.await()
    when {
        !counts.success -> counts.refusal(null, json)
        !images.success -> images.refusal(null, json)
        else -> ListPageResult.Loaded(
            listOf(CollectionEntry.Unsorted(counts.body().unsorted, images.body().items.map { it.id })),
            next = null,
        )
    }
}

internal fun Collection.toDomain() = CollectionEntry.Collection(
    id = id,
    name = name,
    description = description?.takeIf { it.isNotBlank() },
    imageCount = imageCount,
    newestImages = newestImages.take(CollectionEntry.PREVIEWS).map { it.id },
    sectionCount = sectionCount?.toInt() ?: 0,
    imagesOutsideSections = imagesOutsideSections ?: imageCount,
    isHidden = hidden == true,
)
