package io.projectmagnest.collections.domain

import io.projectmagnest.content.Section
import io.projectmagnest.content.CompressActions
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.SectionEditor
import io.projectmagnest.content.SectionResult
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.content.ServerImage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** The only thing the ViewModels of the collections talk to. */
interface CollectionsInteractor : ContentSession, CollectionEditor, SectionEditor, EditActions, CompressActions {

    /** The start of the list as it was kept on the phone, again after every change. Empty when nothing is kept. */
    fun kept(owner: SessionOwner): Flow<List<CollectionEntry>>

    /** Unsorted first, then the collection with the newest addition. The first page is also kept on the phone for [owner]. */
    suspend fun loadPage(owner: SessionOwner, cursor: String?, size: Int): ListPageResult<CollectionEntry>

    /** One entry as it is now. @param id `null` for Unsorted. */
    suspend fun entry(id: String?): CollectionEntryResult

    /** The sections of a collection, in the server's order. */
    suspend fun sections(collectionId: String): SectionsResult

    /** Those the phone remembers from the last time they were read; `null`: nothing is known. */
    fun keptSections(collectionId: String): Flow<List<Section>?>

    /** One section as it is now. */
    suspend fun section(collectionId: String, id: String): SectionResult

    /** The images of [grid], the newest addition first. */
    suspend fun loadImages(grid: ImageGrid, cursor: String?, size: Int): ListPageResult<ServerImage>

    /** Collections, sections and images that turned out to be deleted on the server, see `ContentChanges`. */
    val changes: StateFlow<ChangedContent>

    /** The small preview of an image at the server's current address. Not to be stored (IMG-03). */
    fun previewUrl(imageId: String): String?

    /** The user opens one of these images: the item view goes through them in this order. @param hasSections their collection has some. */
    fun onOpen(grid: ImageGrid, name: String?, hasSections: Boolean, images: List<ServerImage>)
}
