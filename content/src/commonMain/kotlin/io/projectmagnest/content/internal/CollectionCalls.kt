package io.projectmagnest.content.internal

import io.projectmagnest.content.TrashCheck
import io.projectmagnest.apiclient.apis.HiddenCollectionsApi
import io.projectmagnest.content.LibraryDoubt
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
    suspend fun checkTrash(id: String): EditAnswer<TrashCheck>
    suspend fun trash(id: String, withImages: Boolean): EditAnswer<Unit>

    /** Also the images that went with it: the server knows them by the time. */
    suspend fun restore(id: String): EditAnswer<CollectionEntry.Collection>

    /** Answers how many images left the library, or came back. */
    suspend fun setHidden(id: String, isHidden: Boolean): EditAnswer<Long>
    suspend fun add(id: String, images: Map<String, PlaceInCollection?>): EditAnswer<Unit>
    suspend fun remove(id: String, images: List<String>): EditAnswer<Map<String, PlaceInCollection?>>
}

@Inject
@ContributesBinding(AppScope::class)
class ApiCollectionCalls internal constructor(private val api: ApiClient, private val doubt: LibraryDoubt) : CollectionCalls {

    override suspend fun names(): List<NamedCollection>? = api.exchange(onFailure = { null }) { server ->
        val answer = CollectionsApi(server.baseUrl, this).listCollectionNames()
        if (answer.success) answer.body().map { NamedCollection(it.id, it.name, it.hidden == true) } else null
    }.also { names -> if (names != null) doubt.onListed(names.any { it.isHidden }, isAll = true) }

    override suspend fun create(texts: CollectionTexts) = edit({ createCollection(texts.toDto()) }) { it.toDomain() }

    override suspend fun update(id: String, texts: CollectionTexts) = edit({ updateCollection(id, texts.toDto()) }) { it.toDomain() }

    override suspend fun checkTrash(id: String): EditAnswer<TrashCheck> = api.exchange(onFailure = { EditAnswer.Lost }) { server ->
        val answer = HiddenCollectionsApi(server.baseUrl, this).checkCollectionTrash(id)
        answer.response.toEditAnswer(api.json) { answer.body().let { TrashCheck(it.imageCount, it.imagesInNoOtherCollection) } }
    }

    override suspend fun trash(id: String, withImages: Boolean) = edit({ trashCollection(id, withImages) }) { }

    override suspend fun restore(id: String) = edit({ restoreCollection(id, withImages = true) }) { it.toDomain() }

    override suspend fun setHidden(id: String, isHidden: Boolean): EditAnswer<Long> =
        api.exchange(onFailure = { EditAnswer.Lost }) { server ->
            val calls = HiddenCollectionsApi(server.baseUrl, this)
            val answer = if (isHidden) calls.hideCollection(id) else calls.showCollection(id)
            answer.response.toEditAnswer(api.json) { answer.body().images }
        }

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
