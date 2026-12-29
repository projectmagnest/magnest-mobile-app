package io.projectmagnest.uploadqueue.internal

import kotlinx.io.files.Path
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.uploadqueue.SaveQuality
import io.projectmagnest.uploadqueue.UploadProblem
import io.projectmagnest.uploadqueue.UploadTarget
import kotlin.time.Instant

/**
 * One image of the queue as it lies on the phone.
 *
 * @param key identifies this save for the server: a repeated request with it never makes a second copy.
 * @param file the image; after it was sent, the small picture that is left.
 * @param isTold the user knows that this image needs them.
 * @param crop has to be cut out before the image is sent; `null`: nothing to cut, or done already.
 * @param outcome `null` while it has to be sent.
 */
data class Upload(
    val id: String,
    val key: String,
    val owner: SessionOwner,
    val target: UploadTarget,
    val quality: SaveQuality,
    val image: LocalImage,
    val name: String?,
    val file: Path,
    val addedAt: Instant,
    val savesDuplicate: Boolean = false,
    val missingCollection: String? = null,
    val missingSection: String? = null,
    val isTold: Boolean = false,
    val outcome: Outcome? = null,
    val screenshot: Screenshot? = null,
    val crop: CropRect? = null,
)

@Serializable
sealed interface Outcome {
    @Serializable
    @SerialName("duplicate")
    data class Duplicate(val itemId: String, val collectionId: String? = null) : Outcome

    @Serializable
    @SerialName("failed")
    data class Failed(val problem: UploadProblem) : Outcome

    @Serializable
    @SerialName("finished")
    data class Finished(val at: Instant, val itemId: String? = null) : Outcome
}

/** The description next to an image. An update of the app reads what an older version wrote: new fields need a default. */
@Serializable
internal data class StoredUpload(
    val key: String,
    val serverId: String,
    val userId: String,
    val collectionId: String? = null,
    val collectionName: String? = null,
    val sectionId: String? = null,
    val sectionName: String? = null,
    val quality: SaveQuality,
    val format: ImageFormat,
    val sizeBytes: Long,
    val width: Int? = null,
    val height: Int? = null,
    val isAnimated: Boolean = false,
    val name: String? = null,
    val addedAt: Instant,
    val savesDuplicate: Boolean = false,
    val missingCollection: String? = null,
    val missingSection: String? = null,
    val isTold: Boolean = false,
    val outcome: Outcome? = null,
    val isScreenshot: Boolean = false,
    val screenshotApp: String? = null,
    val crop: StoredCrop? = null,
)

@Serializable
internal data class StoredCrop(val left: Int, val top: Int, val width: Int, val height: Int)

internal fun Upload.toStored() = StoredUpload(
    key = key,
    serverId = owner.serverId,
    userId = owner.userId,
    collectionId = target.collectionId,
    collectionName = target.collectionName,
    sectionId = target.sectionId,
    sectionName = target.sectionName,
    quality = quality,
    format = image.format,
    sizeBytes = image.sizeBytes,
    width = image.width,
    height = image.height,
    isAnimated = image.isAnimated,
    name = name,
    addedAt = addedAt,
    savesDuplicate = savesDuplicate,
    missingCollection = missingCollection,
    missingSection = missingSection,
    isTold = isTold,
    outcome = outcome,
    isScreenshot = screenshot != null,
    screenshotApp = screenshot?.app,
    crop = crop?.run { StoredCrop(left, top, width, height) },
)

internal fun StoredUpload.toUpload(id: String, file: Path) = Upload(
    id = id,
    key = key,
    owner = SessionOwner(serverId, userId),
    target = UploadTarget(collectionId, collectionName, sectionId, sectionName),
    quality = quality,
    image = LocalImage(format, sizeBytes, width, height, isAnimated),
    name = name,
    file = file,
    addedAt = addedAt,
    savesDuplicate = savesDuplicate,
    missingCollection = missingCollection,
    missingSection = missingSection,
    isTold = isTold,
    outcome = outcome,
    screenshot = if (isScreenshot) Screenshot(screenshotApp) else null,
    crop = crop?.run { CropRect(left, top, width, height) },
)
