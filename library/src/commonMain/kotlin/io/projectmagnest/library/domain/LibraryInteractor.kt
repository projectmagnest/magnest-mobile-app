package io.projectmagnest.library.domain

import io.projectmagnest.content.CompressActions
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ServerImage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * @param images empty when nothing is kept, or while [isInDoubt].
 * @param isInDoubt something was changed that may hide images, and the server has not listed the library since (MOB-LIB-15).
 */
data class KeptImagesOfLibrary(val images: List<ServerImage> = emptyList(), val isInDoubt: Boolean = false)

/** The only thing the library ViewModel talks to. */
interface LibraryInteractor : ContentSession, CollectionEditor, EditActions, CompressActions {

    /** Images of this phone that are not in the library yet, also those that need the user (MOB-IMG-12). */
    val openUploads: Flow<Int>

    /** Images that turned out to be deleted on the server, see `ContentChanges`. */
    val changes: StateFlow<ChangedContent>

    /** The newest images as they were kept on the phone, again after every change. */
    fun kept(owner: SessionOwner): Flow<KeptImagesOfLibrary>

    /** Newest first. The first page also renews what is kept on the phone, in the background. */
    suspend fun loadPage(cursor: String?, size: Int): ListPageResult<ServerImage>

    /** The small preview of an image at the server's current address. Not to be stored (IMG-03). */
    fun previewUrl(imageId: String): String?

    /** The user opens one of these images: the item view goes through them in this order. */
    fun onOpen(images: List<ServerImage>)
}
