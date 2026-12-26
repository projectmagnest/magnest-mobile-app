package io.projectmagnest.collections.domain

import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ListPageResult
import kotlinx.coroutines.flow.Flow

/** The only thing the ViewModels of the collections talk to. */
interface CollectionsInteractor : ContentSession {

    /** The start of the list as it was kept on the phone, again after every change. Empty when nothing is kept. */
    fun kept(owner: SessionOwner): Flow<List<CollectionEntry>>

    /** Unsorted first, then the collection with the newest addition. The first page is also kept on the phone for [owner]. */
    suspend fun loadPage(owner: SessionOwner, cursor: String?, size: Int): ListPageResult<CollectionEntry>

    /** The small preview of an image at the server's current address. Not to be stored (IMG-03). */
    fun previewUrl(imageId: String): String?
}
