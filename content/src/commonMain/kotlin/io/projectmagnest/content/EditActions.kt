package io.projectmagnest.content

import kotlinx.coroutines.flow.StateFlow

/** What the user decided about the images of a hidden collection. @param withImages those that are only in it go to the trash, too. */
data class HiddenTrash(val check: TrashCheck, val withImages: Boolean)

/** What can be tried again after it failed. */
sealed interface EditAction {
    data class TrashCollection(val id: String, val name: String, val hidden: HiddenTrash? = null) : EditAction
    data class RestoreCollection(val id: String, val name: String) : EditAction

    /** @param isHidden what it is to be. @param isEmpty it has no images. */
    data class SetHidden(val collection: NamedCollection, val isHidden: Boolean, val isEmpty: Boolean = false) : EditAction
    data class DeleteSection(val collectionId: String, val section: NamedSection) : EditAction
    data class RestoreSection(val collectionId: String, val section: NamedSection) : EditAction

    /**
     * @param inCollections see [EditNotice.ImagesTrashed].
     * @param done what was moved before these [ids].
     * @param asked how many images it is about in all.
     */
    data class TrashImages(
        val ids: List<String>,
        val inCollections: Int,
        val done: List<String> = emptyList(),
        val asked: Int = ids.size,
    ) : EditAction

    data class RestoreImages(val ids: List<String>) : EditAction
    data class AddImages(val ids: List<String>, val collections: List<NamedCollection>) : EditAction
    data class TakeOutImages(val ids: List<String>, val collection: NamedCollection) : EditAction

    /** @param places where each image was: it returns there, also to its section. */
    data class PutBackImages(val collection: NamedCollection, val places: Map<String, PlaceInCollection?>) : EditAction

    /** @param to `null`: into no section. @param from see [SectionEditor.moveToSections]. */
    data class MoveImages(val ids: List<String>, val collection: NamedCollection, val to: NamedSection?, val from: String?) : EditAction

    /** @param places the section each image returns to, `null` for none. @param from where they are now. */
    data class MoveImagesBack(val collection: NamedCollection, val places: Map<String, String?>, val from: String?) : EditAction

    /** @param done and [asked]: see [TrashImages]. */
    data class DeleteImages(val ids: List<String>, val done: Int = 0, val asked: Int = ids.size) : EditAction
    data class DeleteCollection(val id: String, val name: String) : EditAction
    data class EmptyTrash(val summary: TrashSummary, val known: Set<String>) : EditAction
    data class CompressImage(val id: String) : EditAction

    /** Several, in the background. @param before the runs there were before. */
    data class CompressImages(val ids: List<String>, val before: Set<String>) : EditAction
}

/** It is never offered again with one tap: the user was asked about what was there then. */
val EditAction.isForGood: Boolean
    get() = when (this) {
        is EditAction.DeleteImages, is EditAction.DeleteCollection, is EditAction.EmptyTrash -> true
        is EditAction.CompressImage, is EditAction.CompressImages -> true
        else -> false
    }

/** What the app says about a change, on whatever screen the user is by then. A smaller number than `asked`: the rest was not done. */
sealed interface EditNotice {
    /** Offers "Undo". */
    data class CollectionTrashed(val id: String, val name: String, val hidden: HiddenTrash? = null) : EditNotice

    /** @param oldName another one than [name] when that was taken meanwhile. */
    data class CollectionRestored(val name: String, val oldName: String) : EditNotice

    /** Offers "Undo". @param images how many left the library; `null` when that is not known or not worth telling. */
    data class CollectionHidden(val collection: NamedCollection, val images: Long?) : EditNotice

    /** @param images how many came back to the library, see [CollectionHidden]. */
    data class CollectionShown(val name: String, val images: Long?) : EditNotice

    /** Offers "Undo". @param imagesBack how many images are in no section now; `null` when it is not known. */
    data class SectionDeleted(val collectionId: String, val section: NamedSection, val imagesBack: Long?) : EditNotice

    /** @param oldName see [CollectionRestored]. */
    data class SectionRestored(val name: String, val oldName: String) : EditNotice

    /**
     * Offers "Undo".
     *
     * @param inCollections one image: in how many collections it was. Several: how many of them were in a collection.
     */
    data class ImagesTrashed(val ids: List<String>, val inCollections: Int, val asked: Int = ids.size) : EditNotice
    data class ImagesRestored(val ids: List<String>, val asked: Int = ids.size) : EditNotice

    /** One image left the trash. It can be opened. @param collections where it is now; empty for Unsorted. */
    data class ImageBroughtBack(val id: String, val collections: List<String>) : EditNotice
    data class ImagesDeleted(val count: Int, val asked: Int = count) : EditNotice
    data class CollectionDeleted(val name: String) : EditNotice
    data class TrashEmptied(val summary: TrashSummary) : EditNotice

    /** @param freedBytes 0 while the original is still in use, by another image or an upload of the last minutes; `null` when it is not known. */
    data class ImageCompressed(val id: String, val freedBytes: Long?) : EditNotice

    /** The server has begun. @param count how many originals; `null` when the answer was lost. */
    data class ImagesCompressing(val count: Int?, val asked: Int? = count) : EditNotice
    data class ImagesCompressed(val summary: CompressionSummary) : EditNotice
    data class ImageNotCompressed(val id: String, val reason: NotCompressed) : EditNotice

    /** @param missing how many of the [asked] ones were deleted meanwhile. */
    data class ImagesAdded(
        val count: Int,
        val collections: List<NamedCollection>,
        val asked: Int = count,
        val missing: Int = 0,
    ) : EditNotice

    /** Offers "Undo". @param places only those that were still in it. */
    data class ImagesTakenOut(
        val collection: NamedCollection,
        val count: Int,
        val places: Map<String, PlaceInCollection?>,
        val asked: Int = count,
    ) : EditNotice

    data class ImagesPutBack(val collection: NamedCollection, val count: Int) : EditNotice

    /**
     * Offers "Undo".
     *
     * @param to `null`: into no section.
     * @param before the section each image was in, `null` for none.
     * @param missing how many of the [asked] ones are not in the collection any more.
     */
    data class ImagesMoved(
        val collection: NamedCollection,
        val to: NamedSection?,
        val before: Map<String, String?>,
        val asked: Int = before.size,
        val missing: Int = 0,
    ) : EditNotice

    /** @param isSectionGone the section they were in was deleted meanwhile: they are in none now. */
    data class ImagesMovedBack(val ids: List<String>, val isSectionGone: Boolean = false) : EditNotice

    /** While [EditFailure.isKnown] is `false`, the app finds out by itself. */
    data class NotDone(val action: EditAction, val reason: EditFailure) : EditNotice {
        val canRetry: Boolean get() = reason.isKnown && reason.failure == ListFailure.Unavailable && !action.isForGood
    }
}

/** @param number another one for every notice, also with the same words. */
data class ShownNotice(val number: Long, val notice: EditNotice)

/**
 * Changes that are done at once and can be taken back (CORE-TRASH-1). They and their "Undo" outlive the screen they were made on.
 *
 * Any number of images: the server takes [IMAGES_AT_ONCE], so more go one group after another. If one fails, what is done stays done.
 * Each returns the images it is done for; if some are missing, a notice says so. `onProgress` gets how many are done so far.
 */
interface EditActions {
    /** The newest one only. */
    val editNotice: StateFlow<ShownNotice?>

    /** Returns whether it is done. If not, a notice says why. @param hidden for a hidden one: what the user was asked. */
    suspend fun moveCollectionToTrash(id: String, name: String, hidden: HiddenTrash? = null): Boolean

    /** "Hide from library" and "Show in library". Like [moveCollectionToTrash]. @param isEmpty it has no images. */
    suspend fun setCollectionHidden(collection: NamedCollection, isHidden: Boolean, isEmpty: Boolean): Boolean

    /** For good after an hour; its images stay in the collection. Like [moveCollectionToTrash]. */
    suspend fun removeSection(collectionId: String, section: NamedSection): Boolean

    /** @param inCollections in how many collections the one image is; `null` to look it up. */
    suspend fun moveImagesToTrash(ids: List<String>, inCollections: Int? = null, onProgress: (Int) -> Unit = {}): Set<String>

    /** Into every one of [collections]. It never takes them out of others. */
    suspend fun addImages(ids: List<String>, collections: List<NamedCollection>, onProgress: (Int) -> Unit = {}): Set<String>
    suspend fun takeOutImages(ids: List<String>, collection: NamedCollection, onProgress: (Int) -> Unit = {}): Set<String>

    /** Within the collection. @param to `null`: into no section. @param from the section they are in, as far as the app knows. */
    suspend fun moveToSection(
        ids: List<String>,
        collection: NamedCollection,
        to: NamedSection?,
        from: String?,
        onProgress: (Int) -> Unit = {},
    ): Set<String>

    /** "Undo" or "Try again" of this notice. */
    fun onNoticeAction(number: Long)
    fun onNoticeSeen(number: Long)

    companion object {
        const val IMAGES_AT_ONCE = 500
    }
}
