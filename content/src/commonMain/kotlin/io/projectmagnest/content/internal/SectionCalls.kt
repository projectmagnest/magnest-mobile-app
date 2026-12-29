package io.projectmagnest.content.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.projectmagnest.apiclient.apis.SectionsApi
import io.projectmagnest.apiclient.infrastructure.HttpResponse
import io.projectmagnest.apiclient.models.SectionDetails
import io.projectmagnest.apiclient.models.SectionPlacement
import io.projectmagnest.apiclient.models.SectionPlacements
import io.projectmagnest.content.Section
import io.projectmagnest.network.ApiClient

/** The requests that change sections, one function each and no decisions: those are made by [DefaultSectionEditor]. */
interface SectionCalls {
    suspend fun create(collectionId: String, name: String): EditAnswer<Section>
    suspend fun rename(collectionId: String, id: String, name: String): EditAnswer<Section>

    /** Returns how many images are in no section now. */
    suspend fun delete(collectionId: String, id: String): EditAnswer<Long>
    suspend fun restore(collectionId: String, id: String): EditAnswer<Section>

    /** Returns where each image was before; those that are not in the collection are missing. */
    suspend fun place(collectionId: String, places: Map<String, String?>): EditAnswer<Map<String, String?>>
}

@Inject
@ContributesBinding(AppScope::class)
class ApiSectionCalls internal constructor(private val api: ApiClient) : SectionCalls {

    override suspend fun create(collectionId: String, name: String) =
        edit({ createSection(collectionId, SectionDetails(name)) }) { it.toDomain() }

    override suspend fun rename(collectionId: String, id: String, name: String) =
        edit({ renameSection(collectionId, id, SectionDetails(name)) }) { it.toDomain() }

    override suspend fun delete(collectionId: String, id: String) = edit({ deleteSection(collectionId, id) }) { it.imagesMovedBack }

    override suspend fun restore(collectionId: String, id: String) = edit({ restoreSection(collectionId, id) }) { it.toDomain() }

    override suspend fun place(collectionId: String, places: Map<String, String?>) =
        edit({ moveToSections(collectionId, placementsOf(places)) }) { it.toPlaces() }

    private suspend fun <D : Any, T> edit(request: suspend SectionsApi.() -> HttpResponse<D>, read: (D) -> T): EditAnswer<T> =
        api.exchange(onFailure = { EditAnswer.Lost }) { server ->
            val answer = SectionsApi(server.baseUrl, this).request()
            answer.response.toEditAnswer(api.json) { read(answer.body()) }
        }
}

/** No section is left out: the server does not take `null`. */
internal fun placementsOf(places: Map<String, String?>) =
    SectionPlacements(places.map { (image, section) -> SectionPlacement(image, section) })

internal fun SectionPlacements.toPlaces(): Map<String, String?> = items.associate { it.itemId to it.sectionId }
