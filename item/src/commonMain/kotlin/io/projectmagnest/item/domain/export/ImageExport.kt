package io.projectmagnest.item.domain.export

import io.projectmagnest.content.StoredFile
import kotlinx.coroutines.flow.StateFlow
import kotlinx.io.files.Path

/**
 * An image that leaves Magnest.
 *
 * @param name of the file, without its ending.
 * @param file `null` while it is not known: then it only works with a file that is already on the phone.
 */
data class ExportImage(val id: String, val name: String, val file: StoredFile?)

enum class SaveFormat { STORED, JPEG, PNG }

/** A copy for another app, which may read it for about an hour. */
data class SharedImage(val path: Path, val mimeType: String)

enum class ExportFailure {
    NoConnection,
    SignedOut,
    NotAllowed,
    Gone,

    /** The phone could not write the file, most likely because it is full. */
    Phone,
}

sealed interface ExportNotice {
    /** It takes longer than a moment. */
    data object Saving : ExportNotice
    data object Saved : ExportNotice
    data class NotSaved(val failure: ExportFailure) : ExportNotice
    data class NotShared(val failure: ExportFailure) : ExportNotice
}

/** "Share" and "Save to phone" (MOB-LIB-10). Neither needs a permission. */
interface ImageExport {
    /** What the user has to know, wherever in the app they are by now. */
    val notice: StateFlow<ExportNotice?>
    fun dismissNotice()

    /** Main-safe. `null` when it failed; [notice] says why. */
    suspend fun share(image: ExportImage): SharedImage?

    /** Goes on when the screen is closed. */
    fun save(image: ExportImage, format: SaveFormat)
}

/** The phone's pictures. */
interface PhoneGallery {
    /** Main-safe. Copies [file] to Pictures › Magnest. It appears there complete or not at all; `false`: not at all. */
    suspend fun save(file: Path, fileName: String, mimeType: String): Boolean
}
