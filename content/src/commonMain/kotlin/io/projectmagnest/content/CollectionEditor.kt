package io.projectmagnest.content

import kotlin.time.Instant

/** @param isKnown `false`: the answer was lost and the server cannot be asked. It may have been done. */
data class EditFailure(val failure: ListFailure, val isKnown: Boolean = true)

sealed interface SaveCollectionResult {
    /** @param collection as it is now. A text that was changed elsewhere meanwhile is in it, too. */
    data class Saved(val collection: CollectionEntry.Collection) : SaveCollectionResult
    data class BadName(val problem: NameProblem) : SaveCollectionResult

    /** The same text was changed elsewhere since the user started. Nothing was saved. */
    data class Conflict(val fields: Set<CollectionField>, val theirs: CollectionTexts) : SaveCollectionResult

    /** In the trash or deleted: [CollectionEditor.restoreCollection] tells which. */
    data object Gone : SaveCollectionResult
    data class Failed(val reason: EditFailure) : SaveCollectionResult
}

sealed interface RestoreCollectionResult {
    /** @param collection with a number behind its name if that was taken meanwhile. */
    data class Restored(val collection: CollectionEntry.Collection) : RestoreCollectionResult
    data class Failed(val reason: EditFailure) : RestoreCollectionResult
}

sealed interface SetHiddenResult {
    /** @param images how many left the library or came back; `null` when the answer was lost and only the outcome is known. */
    data class Done(val images: Long?) : SetHiddenResult
    data class Failed(val reason: EditFailure) : SetHiddenResult
}

/**
 * The server's numbers for the question before a hidden collection goes to the trash (CORE-HID-6).
 *
 * @param onlyHere how many of its [images] are in no other collection. They would appear in the library.
 */
data class TrashCheck(val images: Long, val onlyHere: Long)

sealed interface TrashCheckResult {
    data class Loaded(val check: TrashCheck) : TrashCheckResult
    data class Failed(val failure: ListFailure) : TrashCheckResult
}

/** Where an image is in a collection. @param sectionId `null` for no section. */
data class PlaceInCollection(val addedAt: Instant?, val sectionId: String? = null)

sealed interface RemoveImagesResult {
    /** @param places where each image was; for "Undo". An image that was not in the collection is missing. */
    data class Removed(val places: Map<String, PlaceInCollection?>) : RemoveImagesResult
    data class Failed(val reason: EditFailure) : RemoveImagesResult
}

sealed interface AddImagesResult {
    /** @param missing images that were deleted meanwhile. All others are in the collection. */
    data class Added(val missing: Set<String>) : AddImagesResult

    /** @param reason `Gone`: the collection was deleted. Some of the images may be in it. */
    data class Failed(val reason: EditFailure) : AddImagesResult
}

/**
 * Changes collections and what is in them. Every screen learns of it through [ContentChanges]. What was begun is brought to its end, also
 * when the caller is gone. A `null` where a failure is returned means that it is done.
 */
interface CollectionEditor {
    /** Every collection of the user, the newest addition first. `null` without a usable answer. */
    suspend fun collectionNames(): List<NamedCollection>?

    suspend fun createCollection(texts: CollectionTexts): SaveCollectionResult

    /** Saves what the user changed, and only that. @param base what they started from, as the server gave it. */
    suspend fun saveCollection(id: String, base: CollectionTexts, mine: CollectionTexts): SaveCollectionResult

    /** After an unknown outcome: what the server has now. Changes nothing. @param id `null` for one that was to be created. */
    suspend fun checkCollection(id: String?, mine: CollectionTexts): SaveCollectionResult

    /** Asked before a hidden collection goes to the trash. Needs a server that knows hiding, see [setHidden]. */
    suspend fun checkTrash(id: String): TrashCheckResult

    /** The images stay. @param withImages those that are in no other collection go to the trash with it; only for a hidden collection. */
    suspend fun trashCollection(id: String, withImages: Boolean = false): EditFailure?

    /** With the images that went to the trash with it, if any did. A hidden one is still hidden. */
    suspend fun restoreCollection(id: String): RestoreCollectionResult

    /** Hides its images from the library, or shows them there again (CORE-HID-1, 2). Needs a server that knows it: [ContentSession.knowsSections]. */
    suspend fun setHidden(id: String, isHidden: Boolean): SetHiddenResult

    /** @param images with the time they had been added before, for "Undo"; otherwise `null`. */
    suspend fun addToCollection(id: String, images: Map<String, PlaceInCollection?>): EditFailure?

    /** Like [addToCollection], for several: one that was deleted meanwhile does not hold up the others. */
    suspend fun addImages(id: String, images: Map<String, PlaceInCollection?>): AddImagesResult
    suspend fun removeFromCollection(id: String, images: List<String>): RemoveImagesResult
}
