package io.projectmagnest.trash.ui

import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ServerContact
import io.projectmagnest.content.ServerImage
import io.projectmagnest.content.TrashSummary
import io.projectmagnest.content.TrashedCollection
import io.projectmagnest.content.TrashedImage
import io.projectmagnest.content.TrashedImageResult
import io.projectmagnest.trash.domain.TrashInteractor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

internal val Now = Instant.fromEpochSeconds(1_000_000)

internal fun trashedImage(id: String, days: Int = 30) =
    TrashedImage(ServerImage(id, 4, 3, Now), deletedAt = Now + (days - 30).days, purgeAt = Now + days.days)

internal fun trashedCollection(id: String, days: Int = 30, newest: List<String> = emptyList()) =
    TrashedCollection(id, "Name of $id", newest.size, newest, deletedAt = Now + (days - 30).days, purgeAt = Now + days.days)

/** Lists answer at once with what is set here; changes wait until the test completes them. */
internal class FakeTrashInteractor : TrashInteractor {
    override val source = MutableStateFlow<ContentSource?>(ContentSource(SessionOwner("s1", "alex"), "http://home/"))
    override val contact = MutableStateFlow(ServerContact(times = 1))
    override val canEdit = MutableStateFlow(true)
    override val knowsSections = MutableStateFlow(true)
    override val changes = MutableStateFlow(ChangedContent())
    var searches = 0
    override fun findServer() {
        searches++
    }

    var summary: TrashSummary? = null
    var images: ListPageResult<TrashedImage> = ListPageResult.Loaded(emptyList(), null)
    var collections: ListPageResult<TrashedCollection> = ListPageResult.Loaded(emptyList(), null)
    var image: TrashedImageResult? = null

    fun fill(images: List<TrashedImage>, collections: List<TrashedCollection> = emptyList()) {
        this.images = ListPageResult.Loaded(images, null)
        this.collections = ListPageResult.Loaded(collections, null)
        summary = TrashSummary(30, images.size, collections.size)
    }

    fun reach() {
        contact.value = ServerContact(contact.value.times + 1)
    }

    override suspend fun summary() = summary
    override suspend fun images(cursor: String?, size: Int) = images
    override suspend fun collections(cursor: String?, size: Int) = collections
    override suspend fun image(id: String) = requireNotNull(image)

    /** What was asked for, in words. */
    val asked = mutableListOf<String>()
    var done = CompletableDeferred<Boolean>()

    private suspend fun ask(what: String): Boolean {
        asked += what
        return done.await()
    }

    private suspend fun ask(what: String, ids: List<String>) = if (ask("$what ${ids.joinToString(" ")}")) ids.toSet() else emptySet()

    override suspend fun bringBackImages(ids: List<String>, onProgress: (Int) -> Unit) = ask("restore", ids)
    override suspend fun bringBackCollection(id: String, name: String) = ask("restore collection $id")
    override suspend fun deleteImages(ids: List<String>, onProgress: (Int) -> Unit) = ask("delete", ids)
    override suspend fun deleteCollection(id: String, name: String) = ask("delete collection $id")
    override suspend fun emptyTrash(summary: TrashSummary, known: Set<String>) = ask("empty ${known.sorted().joinToString(" ")}")

    override fun now() = Now
    override fun smallPreviewUrl(imageId: String) = "trash/small/$imageId"
    override fun mediumPreviewUrl(imageId: String) = "trash/medium/$imageId"
    override fun libraryPreviewUrl(imageId: String) = "library/$imageId"
}
