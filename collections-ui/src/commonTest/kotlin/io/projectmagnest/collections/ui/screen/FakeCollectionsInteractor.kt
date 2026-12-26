package io.projectmagnest.collections.ui.screen

import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.collections.domain.CollectionsInteractor
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ServerContact
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

internal val Alex = ContentSource(SessionOwner("s1", "alex"), "http://home/")

internal val Unsorted = CollectionEntry.Unsorted(2, listOf("u1", "u2"))

internal fun collection(number: Int) = CollectionEntry.Collection("c$number", "Name $number", null, 5, listOf("i$number"))

/** Every load waits until the test answers it. */
internal class FakeCollectionsInteractor : CollectionsInteractor {

    override val source = MutableStateFlow<ContentSource?>(Alex)
    override val contact = MutableStateFlow(ServerContact(times = 1))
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

    override fun previewUrl(imageId: String) = source.value?.let { "${it.address}$imageId" }

    fun answer(result: ListPageResult<CollectionEntry>) = loads.last().second.complete(result)

    fun answer(vararg entries: CollectionEntry, next: String? = null) = answer(ListPageResult.Loaded(entries.toList(), next))
}
