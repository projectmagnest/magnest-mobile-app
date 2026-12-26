package io.projectmagnest.content

import kotlinx.coroutines.flow.StateFlow

/** What can be tried again after it failed. */
sealed interface EditAction {
    data class TrashCollection(val id: String, val name: String) : EditAction
    data class RestoreCollection(val id: String, val name: String) : EditAction
    data class TrashImages(val ids: List<String>, val inCollections: Int) : EditAction
    data class RestoreImages(val ids: List<String>) : EditAction
}

/** What the app says about a change, on whatever screen the user is by then. */
sealed interface EditNotice {
    /** Offers "Undo". */
    data class CollectionTrashed(val id: String, val name: String) : EditNotice

    /** @param oldName another one than [name] when that was taken meanwhile. */
    data class CollectionRestored(val name: String, val oldName: String) : EditNotice

    /** Offers "Undo". @param inCollections in how many collections the one image was. */
    data class ImagesTrashed(val ids: List<String>, val inCollections: Int) : EditNotice
    data class ImagesRestored(val ids: List<String>) : EditNotice

    /** While [EditFailure.isKnown] is `false`, the app finds out by itself. */
    data class NotDone(val action: EditAction, val reason: EditFailure) : EditNotice {
        val canRetry: Boolean get() = reason.isKnown && reason.failure == ListFailure.Unavailable
    }
}

/** @param number another one for every notice, also with the same words. */
data class ShownNotice(val number: Long, val notice: EditNotice)

/** Changes that are done at once and can be taken back (CORE-TRASH-1). They and their "Undo" outlive the screen they were made on. */
interface EditActions {
    /** The newest one only. */
    val editNotice: StateFlow<ShownNotice?>

    /** Returns whether it is done. If not, a notice says why. */
    suspend fun moveCollectionToTrash(id: String, name: String): Boolean

    /** @param inCollections in how many collections they are, for the notice. Returns whether it is done, like [moveCollectionToTrash]. */
    suspend fun moveImagesToTrash(ids: List<String>, inCollections: Int): Boolean

    /** "Undo" or "Try again" of this notice. */
    fun onNoticeAction(number: Long)
    fun onNoticeSeen(number: Long)
}
