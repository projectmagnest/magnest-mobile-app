package io.projectmagnest.item.domain

import io.projectmagnest.content.CompressActions
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.ChangedContent
import io.projectmagnest.item.domain.export.ImageExport
import io.projectmagnest.content.StoredImageResult
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageEditor
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.OpenedGrid
import io.projectmagnest.content.SectionEditor
import io.projectmagnest.content.SectionsResult
import kotlinx.coroutines.flow.StateFlow

/** The only thing the ViewModel of the item view talks to. */
interface ItemInteractor : ContentSession, ImageExport, ImageEditor, CollectionEditor, SectionEditor, EditActions, CompressActions {

    /** Images that turned out to be deleted on the server, see `ContentChanges`. */
    val changes: StateFlow<ChangedContent>

    /** What the grid showed when the user opened [imageId]. `null` after Android closed the app. */
    fun takeOpened(grid: ImageGrid, imageId: String): OpenedGrid?

    /** The image as it is now, with its neighbours in [grid]. One that is deleted is also reported to every grid. */
    suspend fun details(imageId: String, grid: ImageGrid?): ImageDetailsResult

    /** Every section of a collection, in the server's order. */
    suspend fun sections(collectionId: String): SectionsResult

    /** The file as the server stores it, on the phone. @param file `null` while it is not known: then only one that is already here. */
    suspend fun stored(imageId: String, file: StoredFile?): StoredImageResult

    /** Previews at the server's current address. Not to be stored (IMG-03). */
    fun smallUrl(imageId: String): String?
    fun mediumUrl(imageId: String): String?
}
