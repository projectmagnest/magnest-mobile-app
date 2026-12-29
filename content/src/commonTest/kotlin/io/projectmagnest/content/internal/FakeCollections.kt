package io.projectmagnest.content.internal

import io.projectmagnest.content.TrashCheck
import io.projectmagnest.content.PlaceInCollection
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.CollectionLists
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.NamedCollection
import kotlinx.coroutines.CompletableDeferred
import kotlin.time.Instant

/** A server with collections. */
internal class FakeCollections : CollectionCalls, CollectionLists {

    private val texts = linkedMapOf<String, CollectionTexts>()
    private val counts = mutableMapOf<String, Long>()
    val trashed = mutableSetOf<String>()
    val hidden = mutableSetOf<String>()

    /** How many images only these hidden collections hold. */
    var onlyHere = 0L

    /** Collections whose images went to the trash with them. */
    val trashedWithImages = mutableSetOf<String>()
    val images = mutableMapOf<String, MutableMap<String, PlaceInCollection?>>()
    val count get() = texts.size

    /** Images that were deleted: the server then refuses all images of a request. */
    var deletedImages = emptySet<String>()
    val adds = mutableListOf<Int>()
    var canRead = true

    /** Every change is done or not, and its answer never arrives. */
    var loses = false
    var losesOnce = false
    var doesIt = true
    var refusal: String? = null
    var afterChange: () -> Unit = {}
    var gate: CompletableDeferred<Unit>? = null

    fun put(id: String, texts: CollectionTexts, images: Long = 0) {
        this.texts[id] = texts
        counts[id] = images
    }

    fun textsOf(id: String) = texts[id]

    private fun of(id: String) = texts.getValue(id).let {
        CollectionEntry.Collection(id, it.name, it.description.ifEmpty { null }, counts[id] ?: 0, emptyList(), isHidden = id in hidden)
    }

    private fun isThere(id: String) = id in texts && id !in trashed

    private suspend fun <T> change(isPossible: Boolean = true, name: Pair<String?, String>? = null, apply: () -> T): EditAnswer<T> {
        gate?.await()
        refusal?.let { return EditAnswer.Refused(ListFailure.Unavailable, it) }
        if (!isPossible && !loses) return EditAnswer.Refused(ListFailure.Gone, "content.collection-not-found")
        val isTaken = name != null && texts.any { (id, it) -> id != name.first && isThere(id) && it.name.equals(name.second, true) }
        if (isTaken && !loses) return EditAnswer.Refused(ListFailure.Unavailable, "content.collection-name-taken")
        val value = if (doesIt && isPossible && !isTaken) apply() else null
        afterChange()
        if (loses || losesOnce || value == null) return EditAnswer.Lost.also { losesOnce = false }
        return EditAnswer.Done(value)
    }

    override suspend fun names() = if (canRead) {
        texts.filterKeys(::isThere).map {
            NamedCollection(it.key, it.value.name, it.key in hidden)
        }
    } else {
        null
    }

    override suspend fun create(texts: CollectionTexts) = change(name = null to texts.name) {
        val id = "new${this.texts.size}"
        put(id, texts)
        of(id)
    }

    override suspend fun update(id: String, texts: CollectionTexts) = change(isThere(id), id to texts.name) {
        put(id, texts, counts[id] ?: 0)
        of(id)
    }

    override suspend fun checkTrash(id: String): EditAnswer<TrashCheck> = when {
        !canRead -> EditAnswer.Lost
        !isThere(id) -> EditAnswer.Refused(ListFailure.Gone, "content.collection-not-found")
        else -> EditAnswer.Done(TrashCheck(counts[id] ?: 0, onlyHere))
    }

    override suspend fun trash(id: String, withImages: Boolean) = change(isThere(id)) {
        trashed += id
        if (withImages) trashedWithImages += id
    }

    override suspend fun restore(id: String) = change(id in trashed) {
        trashed -= id
        trashedWithImages -= id
        of(id)
    }

    override suspend fun setHidden(id: String, isHidden: Boolean) = change(isThere(id)) {
        val isNew = if (isHidden) hidden.add(id) else hidden.remove(id)
        if (isNew) onlyHere else 0L
    }

    override suspend fun add(id: String, images: Map<String, PlaceInCollection?>): EditAnswer<Unit> {
        adds += images.size
        if (images.keys.any { it in deletedImages }) return EditAnswer.Refused(ListFailure.Gone, "content.item-not-found")
        return putInto(id, images)
    }

    private suspend fun putInto(id: String, images: Map<String, PlaceInCollection?>) = change(isThere(id)) {
        val known = this.images.getOrPut(id) { mutableMapOf() }
        images.forEach { (image, place) -> if (image !in known) known[image] = place ?: Added }
    }

    override suspend fun remove(id: String, images: List<String>) = change<Map<String, PlaceInCollection?>>(isThere(id)) {
        val known = this.images.getOrPut(id) { mutableMapOf() }
        images.filter { it in known }.associateWith { known.remove(it) }
    }

    override suspend fun page(cursor: String?, size: Int): ListPageResult<CollectionEntry> = error("not used")

    override suspend fun entry(id: String?): CollectionEntryResult = when {
        !canRead -> CollectionEntryResult.Failed(ListFailure.Unavailable)
        id == null || !isThere(id) -> CollectionEntryResult.Failed(ListFailure.Gone)
        else -> CollectionEntryResult.Loaded(of(id))
    }

    companion object {
        val Added = PlaceInCollection(Instant.fromEpochSeconds(500))
    }
}
