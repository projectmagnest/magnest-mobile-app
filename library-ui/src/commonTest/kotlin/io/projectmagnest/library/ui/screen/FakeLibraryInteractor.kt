package io.projectmagnest.library.ui.screen

import io.projectmagnest.content.ChangedContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.content.ServerImage
import io.projectmagnest.library.domain.LibraryInteractor
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ServerContact
import kotlin.time.Instant

/** Image 0 is the newest. */
internal fun image(number: Int) = ServerImage("i$number", 400, 300, Instant.fromEpochSeconds(1_000_000L - number))

internal val Alex = ContentSource(SessionOwner("s1", "alex"), "http://home/")

/** Every load waits until the test answers it. */
internal class FakeLibraryInteractor : LibraryInteractor {

    override val source = MutableStateFlow<ContentSource?>(Alex)
    val keptImages = MutableStateFlow(emptyList<ServerImage>())
    val loads = mutableListOf<Pair<String?, CompletableDeferred<ListPageResult<ServerImage>>>>()

    override val contact = MutableStateFlow(ServerContact(times = 1))
    override val canEdit = MutableStateFlow(true)
    override val openUploads = MutableStateFlow(0)
    override val changes = MutableStateFlow(ChangedContent())
    var searches = 0
    override fun findServer() {
        searches++
    }

    fun lose() {
        contact.value = contact.value.copy(isLost = true)
    }

    fun reach() {
        contact.value = ServerContact(contact.value.times + 1)
    }

    override fun kept(owner: SessionOwner) = keptImages

    override suspend fun loadPage(cursor: String?, size: Int): ListPageResult<ServerImage> {
        val answer = CompletableDeferred<ListPageResult<ServerImage>>()
        loads += cursor to answer
        return answer.await()
    }

    override fun previewUrl(imageId: String) = source.value?.let { "${it.address}$imageId" }

    var opened = emptyList<ServerImage>()
    override fun onOpen(images: List<ServerImage>) {
        opened = images
    }

    fun answer(result: ListPageResult<ServerImage>) = loads.last().second.complete(result)

    fun answer(numbers: IntRange, next: String?) = answer(ListPageResult.Loaded(numbers.map(::image), next))
}
