package io.projectmagnest.content.internal

import kotlinx.coroutines.flow.flowOf
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.Section
import io.projectmagnest.content.SectionLists
import io.projectmagnest.content.SectionResult
import io.projectmagnest.content.SectionsResult

/** A server with the sections of the collection `m`. */
internal class FakeSections : SectionCalls, SectionLists {

    val sections = linkedMapOf<String, Section>()
    val deleted = mutableMapOf<String, Section>()
    var canRead = true

    /** Every change is done or not, and its answer never arrives. */
    var loses = false
    var doesIt = true
    var refusal: String? = null
    var isCollectionGone = false
    var afterChange: () -> Unit = {}

    fun put(id: String, name: String, images: Long = 0) {
        sections[id] = Section(id, "m", name, images, null)
    }

    private fun <T> change(isPossible: Boolean = true, name: Pair<String?, String>? = null, apply: () -> T): EditAnswer<T> {
        val isTaken = name != null && sections.values.any { it.id != name.first && it.name.equals(name.second, true) }
        val refused = when {
            isCollectionGone -> EditAnswer.Refused(ListFailure.Gone, COLLECTION_NOT_FOUND)
            refusal != null -> EditAnswer.Refused(ListFailure.Unavailable, refusal)
            !isPossible -> EditAnswer.Refused(ListFailure.SectionGone, SECTION_NOT_FOUND)
            isTaken -> EditAnswer.Refused(ListFailure.Unavailable, "content.section-name-taken")
            else -> null
        }
        if (refused != null && !loses) return refused
        val done = if (refused == null && doesIt) EditAnswer.Done(apply()) else null
        afterChange()
        return if (loses) EditAnswer.Lost else done ?: EditAnswer.Lost
    }

    override suspend fun create(collectionId: String, name: String) = change(name = null to name) {
        val id = "new${sections.size}"
        put(id, name)
        sections.getValue(id)
    }

    override suspend fun rename(collectionId: String, id: String, name: String) = change(id in sections, id to name) {
        sections.getValue(id).copy(name = name).also { sections[id] = it }
    }

    override suspend fun delete(collectionId: String, id: String) = change(id in sections) {
        val section = sections.getValue(id)
        sections -= id
        deleted[id] = section
        section.imageCount
    }

    override suspend fun restore(collectionId: String, id: String) = change(id in deleted) {
        val section = deleted.getValue(id)
        val isTaken = sections.values.any { it.name == section.name }
        deleted -= id
        section.copy(name = if (isTaken) "${section.name} 2" else section.name).also { sections[id] = it }
    }

    /** The images of the collection, and the section each one is in. */
    val places = mutableMapOf<String, String?>()

    /** How many images came with each request. */
    val moves = mutableListOf<Int>()

    override suspend fun place(collectionId: String, places: Map<String, String?>): EditAnswer<Map<String, String?>> {
        moves += places.size
        return change(places.values.all { it == null || it in sections }) {
            val known = places.filterKeys { it in this.places }
            known.mapValues { this.places[it.key] }.also { this.places += known }
        }
    }

    override fun kept(collectionId: String) = flowOf<List<Section>?>(null)

    override suspend fun sections(collectionId: String): SectionsResult = when {
        !canRead -> SectionsResult.Failed(ListFailure.Unavailable)
        isCollectionGone -> SectionsResult.Failed(ListFailure.Gone)
        else -> SectionsResult.Loaded(sections.values.toList())
    }

    override suspend fun section(collectionId: String, id: String): SectionResult = when {
        !canRead -> SectionResult.Failed(ListFailure.Unavailable)
        isCollectionGone -> SectionResult.Failed(ListFailure.Gone)
        else -> sections[id]?.let(SectionResult::Loaded) ?: SectionResult.Failed(ListFailure.SectionGone)
    }
}
