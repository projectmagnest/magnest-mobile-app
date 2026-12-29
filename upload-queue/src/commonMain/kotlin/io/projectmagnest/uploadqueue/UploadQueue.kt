package io.projectmagnest.uploadqueue

import kotlinx.coroutines.flow.Flow
import kotlinx.io.files.Path
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.Screenshot
import kotlin.time.Instant

/** What the server keeps. Animated images are never compressed; that is the server's rule. */
enum class SaveQuality { ORIGINAL, COMPRESSED }

/** The collection the user chose, and its section. Without an id: Unsorted, or no section. The names are what the user saw, for messages. */
data class UploadTarget(
    val collectionId: String? = null,
    val collectionName: String? = null,
    val sectionId: String? = null,
    val sectionName: String? = null,
) {
    fun withoutSection() = copy(sectionId = null, sectionName = null)
}

/**
 * @param fileName of the image in the folder that is handed over.
 * @param name what the other app calls the image.
 * @param screenshot `null` for an ordinary image.
 * @param crop the part to upload; `null`: the file as it is.
 */
data class NewUpload(
    val fileName: String,
    val image: LocalImage,
    val name: String?,
    val screenshot: Screenshot? = null,
    val crop: CropRect? = null,
)

/** One share: all its images go to the same place in the same quality. */
data class NewBatch(val owner: SessionOwner, val target: UploadTarget, val quality: SaveQuality, val uploads: List<NewUpload>)

/**
 * A saved image in the queue.
 *
 * @param picture a file that shows the image: the image itself while it waits, a small one afterwards. `null`: there is none.
 * @param crop the part of [picture] that is saved; `null`: all of it.
 * @param missingCollection the name of the collection the user chose, when it was deleted meanwhile and the image goes to Unsorted.
 * @param missingSection the name of the section the user chose, when only that was deleted and the image goes to no section.
 */
data class QueuedUpload(
    val id: String,
    val target: UploadTarget,
    val image: LocalImage,
    val name: String?,
    val picture: Path?,
    val addedAt: Instant,
    val state: UploadState,
    val missingCollection: String? = null,
    val missingSection: String? = null,
    val screenshot: Screenshot? = null,
    val crop: CropRect? = null,
)

sealed interface UploadState {
    /** Its turn comes. */
    data object Waiting : UploadState

    /** @param percent of the bytes that were sent; 100 while the server works on the image. */
    data class Uploading(val percent: Int) : UploadState

    /** The server cannot be reached, or asked to come back later. It is tried again by itself. */
    data object WaitingForServer : UploadState

    /** The user wants to send on Wi-Fi only, and the phone has none. */
    data object WaitingForWifi : UploadState

    /** The session has ended. It goes on when the same user has signed in again. */
    data object WaitingForSignIn : UploadState

    /**
     * The user has this very file already as [itemId]. Nothing was saved.
     *
     * @param collectionId only when it is hidden from the library: the hidden collection it is in.
     */
    data class AlreadySaved(val itemId: String, val collectionId: String? = null) : UploadState

    data class Failed(val problem: UploadProblem) : UploadState

    /** @param itemId of the image in the library. */
    data class Finished(val at: Instant, val itemId: String? = null) : UploadState

    /** Still on its way, without the user. */
    val isWaiting: Boolean get() = !needsUser && this !is Finished

    val needsUser: Boolean get() = this is AlreadySaved || this is Failed
}

/** Why the server did not take an image. [canPass]: another try may work. */
enum class UploadProblem(val canPass: Boolean = false) {
    NOT_SUPPORTED,
    TOO_LARGE,
    TOO_MANY_PIXELS,
    UNREADABLE,
    DISK_FULL(canPass = true),

    /** A reason this version of the app does not know. */
    REFUSED(canPass = true),
}

/**
 * The images on their way to the server. They are sent one after another, also after the app was closed, and only as the user who saved them
 * and to the server they were saved for (MOB-IMG-8, 10, 12).
 */
interface UploadQueue {

    /**
     * What the current user saved, the oldest first, with everything that finished in the last day. Of a user whose session ended by
     * itself too; nothing after signing out.
     */
    val uploads: Flow<List<QueuedUpload>>

    /**
     * Takes over the images in [folder], which must lie in the app's folder outside of backups. When this returns `true`, all of them are
     * safe on the phone's storage and [folder] is gone. `false`: there is no room, nothing was added and [folder] is unchanged.
     */
    suspend fun add(folder: Path, batch: NewBatch): Boolean

    /** Tries everything that waits now, and looks for the server. */
    fun retryNow()

    /** One that [UploadState.Failed], for a reason that can pass. */
    suspend fun retry(id: String)

    /** One that is [UploadState.AlreadySaved]: the library gets a second copy. */
    suspend fun saveAnyway(id: String)

    /** Does nothing while the image is being sent. */
    suspend fun delete(id: String)

    /** The user sees the queue, or does not any more. What they see is not announced in a notification. */
    fun onShown(isShown: Boolean)

    /** The phone asked the user whether notifications are allowed, and got an answer. */
    fun onNotificationsAnswered()

    /** Everything of everybody: the user signs out or changes the server, and was asked before. Ends an upload that runs. */
    suspend fun deleteAll()
}
