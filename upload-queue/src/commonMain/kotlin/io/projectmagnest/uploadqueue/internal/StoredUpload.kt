package io.projectmagnest.uploadqueue.internal

import kotlinx.io.files.Path
import kotlinx.serialization.Serializable
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.uploadqueue.QueuedUpload
import io.projectmagnest.uploadqueue.SaveQuality
import io.projectmagnest.uploadqueue.UploadTarget
import kotlin.time.Instant

/** The description next to an image. An update of the app reads what an older version wrote: new fields need a default. */
@Serializable
internal data class StoredUpload(
    val key: String,
    val serverId: String,
    val userId: String,
    val collectionId: String? = null,
    val collectionName: String? = null,
    val quality: SaveQuality,
    val format: ImageFormat,
    val sizeBytes: Long,
    val width: Int? = null,
    val height: Int? = null,
    val isAnimated: Boolean = false,
    val name: String? = null,
    val addedAt: Instant,
)

internal fun QueuedUpload.toStored() = StoredUpload(
    key = key,
    serverId = owner.serverId,
    userId = owner.userId,
    collectionId = target.collectionId,
    collectionName = target.collectionName,
    quality = quality,
    format = image.format,
    sizeBytes = image.sizeBytes,
    width = image.width,
    height = image.height,
    isAnimated = image.isAnimated,
    name = name,
    addedAt = addedAt,
)

internal fun StoredUpload.toUpload(id: String, file: Path) = QueuedUpload(
    id = id,
    key = key,
    owner = SessionOwner(serverId, userId),
    target = UploadTarget(collectionId, collectionName),
    quality = quality,
    image = LocalImage(format, sizeBytes, width, height, isAnimated),
    name = name,
    file = file,
    addedAt = addedAt,
)
