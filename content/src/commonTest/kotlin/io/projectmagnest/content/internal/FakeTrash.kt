package io.projectmagnest.content.internal

import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.ServerImage
import io.projectmagnest.content.TrashLists
import io.projectmagnest.content.TrashSummary
import io.projectmagnest.content.TrashedCollection
import io.projectmagnest.content.TrashedImage
import io.projectmagnest.content.TrashedImageDetails
import io.projectmagnest.content.TrashedImageResult
import kotlin.time.Instant

/** The trash of a server. Collections are listed one per page. */
internal class FakeTrash :
    TrashLists,
    TrashCalls {
    /** By the image's id, the collections it returns to. */
    val images = mutableMapOf<String, List<String>>()
    val collections = mutableListOf<String>()

    var canRead = true
    var refuses: ListFailure? = null

    /** So many answers get lost. [doesIt]: the server has done it nevertheless. */
    var loses = 0
    var doesIt = true

    /** The server is away right after a change. */
    var afterChange: () -> Unit = {}
    val requests = mutableListOf<String>()

    private val at = Instant.fromEpochSeconds(0)

    private fun change(name: String, apply: () -> Unit): EditAnswer<Unit> {
        requests += name
        refuses?.let { return EditAnswer.Refused(it, null) }
        val isLost = loses > 0
        if (isLost) loses--
        if (!isLost || doesIt) apply()
        afterChange()
        return if (isLost) EditAnswer.Lost else EditAnswer.Done(Unit)
    }

    override suspend fun deleteImages(ids: List<String>) = change("images ${ids.size}") { images -= ids.toSet() }

    override suspend fun deleteCollection(id: String) = change("collection $id") { collections -= id }

    override suspend fun empty() = change("empty") {
        images.clear()
        collections.clear()
    }

    override suspend fun summary() = if (canRead) TrashSummary(30, images.size, collections.size) else null

    override suspend fun images(cursor: String?, size: Int) = error("not used")

    override suspend fun collections(cursor: String?, size: Int): ListPageResult<TrashedCollection> {
        if (!canRead) return ListPageResult.Failed(ListFailure.Unavailable)
        val index = cursor?.toInt() ?: 0
        val page = collections.drop(index).take(1).map { TrashedCollection(it, it, 0, emptyList(), at, at) }
        return ListPageResult.Loaded(page, (index + 1).takeIf { it < collections.size }?.toString())
    }

    override suspend fun image(id: String): TrashedImageResult {
        if (!canRead) return TrashedImageResult.Failed(ListFailure.Unavailable)
        val places = images[id] ?: return TrashedImageResult.Failed(ListFailure.Gone)
        return TrashedImageResult.Loaded(
            TrashedImageDetails(TrashedImage(ServerImage(id, 4, 3, at), at, at), 9, places.map { NamedCollection(it, it) }),
        )
    }
}
