package io.projectmagnest.uploadqueue

import kotlinx.coroutines.flow.StateFlow
import kotlinx.io.files.Path
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.localimages.LocalImage
import kotlin.time.Instant

/** What the server keeps. Animated images are never compressed; that is the server's rule. */
enum class SaveQuality { ORIGINAL, COMPRESSED }

/** The collection the user chose. Without an id: Unsorted. The name is what the user saw, for messages. */
data class UploadTarget(val collectionId: String? = null, val collectionName: String? = null)

/**
 * @param fileName of the image in the folder that is handed over.
 * @param name what the other app calls the image.
 */
data class NewUpload(val fileName: String, val image: LocalImage, val name: String?)

/** One share: all its images go to the same place in the same quality. */
data class NewBatch(val owner: SessionOwner, val target: UploadTarget, val quality: SaveQuality, val uploads: List<NewUpload>)

/**
 * A saved image in the queue.
 *
 * @param key identifies this save for the server: a repeated request with it never makes a second copy.
 * @param file the image as it was shared.
 */
data class QueuedUpload(
    val id: String,
    val key: String,
    val owner: SessionOwner,
    val target: UploadTarget,
    val quality: SaveQuality,
    val image: LocalImage,
    val name: String?,
    val file: Path,
    val addedAt: Instant,
)

interface UploadQueue {

    /** Everything that waits, of every owner, the oldest first. Empty until the queue has been read after the start of the app. */
    val uploads: StateFlow<List<QueuedUpload>>

    /**
     * Takes over the images in [folder], which must lie in the app's folder outside of backups. When this returns `true`, all of them are
     * safe on the phone's storage and [folder] is gone. `false`: there is no room, nothing was added and [folder] is unchanged.
     */
    suspend fun add(folder: Path, batch: NewBatch): Boolean
}
