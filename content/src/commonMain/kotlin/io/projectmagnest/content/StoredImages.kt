package io.projectmagnest.content

import io.projectmagnest.auth.SessionOwner
import kotlinx.io.files.Path

sealed interface StoredImageResult {
    /** The place holds until the app is closed or the owner changes. */
    data class Ready(val path: Path) : StoredImageResult
    data class Failed(val failure: ListFailure) : StoredImageResult
}

/** What the server can make of a stored file. Of a moving image it takes the first picture. */
enum class ImageConversion(val format: String) {
    JPEG("jpeg"),
    PNG("png"),
}

/**
 * The files of the server that were opened: for zooming in, for moving images, for sharing. They stay on the phone, outside of backups, up
 * to a limit; the one that was not used for the longest time goes first. They belong to one user on one server and are deleted with a sign-out.
 */
interface StoredImages {

    /**
     * Main-safe. Loads the file only if it is not on the phone yet.
     *
     * @param file as the server described it last; `null` while that is not known, then only a file on the phone is found.
     */
    suspend fun get(owner: SessionOwner, imageId: String, file: StoredFile?): StoredImageResult

    /** Main-safe. A new file every time, which the caller deletes. It can take the server minutes. */
    suspend fun convert(owner: SessionOwner, imageId: String, to: ImageConversion): StoredImageResult
}
