package io.projectmagnest.content.internal

import io.projectmagnest.content.PlaceInCollection
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.projectmagnest.apiclient.apis.CollectionsApi
import io.projectmagnest.apiclient.infrastructure.HttpResponse
import io.projectmagnest.apiclient.models.CollectionAddition
import io.projectmagnest.apiclient.models.CollectionAdditions
import io.projectmagnest.apiclient.models.CollectionDetails
import io.projectmagnest.apiclient.models.ItemIds
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.network.ApiClient

/** The requests that change collections, one function each and no decisions: those are made by [DefaultCollectionEditor]. */
interface CollectionCalls {
    suspend fun names(): List<NamedCollection>?
    suspend fun create(texts: CollectionTexts): EditAnswer<CollectionEntry.Collection>
    suspend fun update(id: String, texts: CollectionTexts): EditAnswer<CollectionEntry.Collection>
    suspend fun trash(id: String): EditAnswer<Unit>
    suspend fun restore(id: String): EditAnswer<CollectionEntry.Collection>
    suspend fun add(id: String, images: Map<String, PlaceInCollection?>): EditAnswer<Unit>
    suspend fun remove(id: String, images: List<String>): EditAnswer<Map<String, PlaceInCollection?>>
}

@Inject
@ContributesBinding(AppScope::class)
class ApiCollectionCalls internal constructor(private val api: ApiClient) : CollectionCalls {

    override suspend fun names(): List<NamedCollection>? = api.exchange(onFailure = { null }) { server ->
        val answer = CollectionsApi(server.baseUrl, this).listCollectionNames()
        if (answer.success) answer.body().map { NamedCollection(it.id, it.name) } else null
    }

    override suspend fun create(texts: CollectionTexts) = edit({ createCollection(texts.toDto()) }) { it.toDomain() }

    override suspend fun update(id: String, texts: CollectionTexts) = edit({ updateCollection(id, texts.toDto()) }) { it.toDomain() }

    override suspend fun trash(id: String) = edit({ trashCollection(id) }) { }

    override suspend fun restore(id: String) = edit({ restoreCollection(id) }) { it.toDomain() }

    override suspend fun add(id: String, images: Map<String, PlaceInCollection?>) =
        edit({ addToCollection(id, additionsOf(images)) }) { }

    override suspend fun remove(id: String, images: List<String>) =
        edit({ removeFromCollection(id, ItemIds(images)) }) { placesOf(it.items) }

    private suspend fun <D : Any, T> edit(request: suspend CollectionsApi.() -> HttpResponse<D>, read: (D) -> T): EditAnswer<T> =
        api.exchange(onFailure = { EditAnswer.Lost }) { server ->
            val answer = CollectionsApi(server.baseUrl, this).request()
            answer.response.toEditAnswer(api.json) { read(answer.body()) }
        }
}

internal fun additionsOf(images: Map<String, PlaceInCollection?>) =
    CollectionAdditions(images.map { (image, place) -> CollectionAddition(image, place?.addedAt, place?.sectionId) })

internal fun placesOf(items: List<CollectionAddition>): Map<String, PlaceInCollection?> =
    items.associate { it.itemId to PlaceInCollection(it.addedAt, it.sectionId) }

/** Empty instead of null: null would not be sent at all. */
private fun CollectionTexts.toDto() = CollectionDetails(name, description)
