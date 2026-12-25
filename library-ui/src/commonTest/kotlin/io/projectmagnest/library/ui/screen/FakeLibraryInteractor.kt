package io.projectmagnest.library.ui.screen

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.library.domain.LibraryImage
import io.projectmagnest.library.domain.LibraryInteractor
import io.projectmagnest.library.domain.LibraryOwner
import io.projectmagnest.library.domain.LibraryPageResult
import io.projectmagnest.library.domain.LibrarySource
import io.projectmagnest.library.domain.ServerContact
import kotlin.time.Instant

/** Image 0 is the newest. */
internal fun image(number: Int) = LibraryImage("i$number", 400, 300, Instant.fromEpochSeconds(1_000_000L - number))

internal val Alex = LibrarySource(LibraryOwner("s1", "alex"), "http://home/")

/** Every load waits until the test answers it. */
internal class FakeLibraryInteractor : LibraryInteractor {

    override val source = MutableStateFlow<LibrarySource?>(Alex)
    val keptImages = MutableStateFlow(emptyList<LibraryImage>())
    val loads = mutableListOf<Pair<String?, CompletableDeferred<LibraryPageResult>>>()

    override val contact = MutableStateFlow(ServerContact(times = 1))
    override val openUploads = MutableStateFlow(0)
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

    override fun kept(owner: LibraryOwner) = keptImages

    override suspend fun loadPage(cursor: String?, size: Int): LibraryPageResult {
        val answer = CompletableDeferred<LibraryPageResult>()
        loads += cursor to answer
        return answer.await()
    }

    override fun previewUrl(imageId: String) = source.value?.let { "${it.address}$imageId" }

    fun answer(result: LibraryPageResult) = loads.last().second.complete(result)

    fun answer(numbers: IntRange, next: String?) = answer(LibraryPageResult.Loaded(numbers.map(::image), next))
}
