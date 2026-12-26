package io.projectmagnest.collections.ui.screen

import io.projectmagnest.content.ChangedContent
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.collections.domain.CollectionsInteractor
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ServerContact
import io.projectmagnest.content.ServerImage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Instant

internal val Alex = ContentSource(SessionOwner("s1", "alex"), "http://home/")

internal val Unsorted = CollectionEntry.Unsorted(2, listOf("u1", "u2"))

internal fun collection(number: Int) = CollectionEntry.Collection("c$number", "Name $number", null, 5, listOf("i$number"))

internal fun image(number: Int) = ServerImage("i$number", 400, 300, Instant.fromEpochSeconds(1_000_000L - number))

/** Every load waits until the test answers it. */
internal class FakeCollectionsInteractor : CollectionsInteractor {

    override val source = MutableStateFlow<ContentSource?>(Alex)
    override val contact = MutableStateFlow(ServerContact(times = 1))
    override val canEdit = MutableStateFlow(true)
    val keptEntries = MutableStateFlow(emptyList<CollectionEntry>())
    val loads = mutableListOf<Pair<String?, CompletableDeferred<ListPageResult<CollectionEntry>>>>()
    var searches = 0

    override fun findServer() {
        searches++
    }

    override fun kept(owner: SessionOwner) = keptEntries

    override suspend fun loadPage(owner: SessionOwner, cursor: String?, size: Int): ListPageResult<CollectionEntry> {
        val answer = CompletableDeferred<ListPageResult<CollectionEntry>>()
        loads += cursor to answer
        return answer.await()
    }

    override val changes = MutableStateFlow(ChangedContent())

    var entries = mutableMapOf<String?, CollectionEntryResult>()
    override suspend fun entry(id: String?) = entries[id] ?: CollectionEntryResult.Failed(ListFailure.Unavailable)

    val imageLoads = mutableListOf<Triple<String?, String?, CompletableDeferred<ListPageResult<ServerImage>>>>()

    override suspend fun loadImages(id: String?, cursor: String?, size: Int): ListPageResult<ServerImage> {
        val answer = CompletableDeferred<ListPageResult<ServerImage>>()
        imageLoads += Triple(id, cursor, answer)
        return answer.await()
    }

    fun answerImages(result: ListPageResult<ServerImage>) = imageLoads.last().third.complete(result)

    fun answerImages(numbers: IntRange, next: String? = null) = answerImages(ListPageResult.Loaded(numbers.map(::image), next))

    override fun previewUrl(imageId: String) = source.value?.let { "${it.address}$imageId" }

    var opened: Triple<String?, String?, List<ServerImage>>? = null
    override fun onOpen(id: String?, name: String?, images: List<ServerImage>) {
        opened = Triple(id, name, images)
    }

    fun answer(result: ListPageResult<CollectionEntry>) = loads.last().second.complete(result)

    fun answer(vararg entries: CollectionEntry, next: String? = null) = answer(ListPageResult.Loaded(entries.toList(), next))
}
