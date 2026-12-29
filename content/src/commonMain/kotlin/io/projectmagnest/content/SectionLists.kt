package io.projectmagnest.content

import kotlinx.coroutines.flow.Flow

/** A named part of one collection (CORE-SEC-1). @param newestImage the id of the image on its card; `null` when it is empty. */
data class Section(
    val id: String,
    val collectionId: String,
    val name: String,
    val imageCount: Long,
    val newestImage: String?,
)

/** Only for a server that knows sections, see [ContentSession.knowsSections]. */
interface SectionLists {
    /** All of them in the server's order. A few requests at most: a collection has some hundred sections, not thousands. */
    suspend fun sections(collectionId: String): SectionsResult

    /** Those that were read last, while they are kept on the phone; `null`: nothing is known about this collection. */
    fun kept(collectionId: String): Flow<List<Section>?>

    /** One as it is now. */
    suspend fun section(collectionId: String, id: String): SectionResult
}

sealed interface SectionsResult {
    data class Loaded(val sections: List<Section>) : SectionsResult

    /** [ListFailure.Gone]: the collection. */
    data class Failed(val failure: ListFailure) : SectionsResult
}

sealed interface SectionResult {
    data class Loaded(val section: Section) : SectionResult
    data class Failed(val failure: ListFailure) : SectionResult
}
