package io.projectmagnest.saving.domain.choices

import io.projectmagnest.uploadqueue.SaveQuality

/** @param isHidden what is saved into it does not appear in the library (CORE-HID-5). */
data class SaveCollection(val id: String, val name: String, val isHidden: Boolean = false)

data class SaveSection(val id: String, val name: String)

/** The sections of one collection, in the server's order. @param isCurrent `false`: remembered from an earlier answer. */
data class SaveSections(val sections: List<SaveSection>, val isCurrent: Boolean)

/**
 * The user's and the server's rules for saving.
 *
 * @param maxFileSize in bytes, before compressing.
 * @param maxSide of a compressed image, in pixels.
 * @param originalsAllowed `false`: the admin wants every image compressed, and there is nothing to choose.
 */
data class SaveRules(
    val maxFileSize: Long,
    val maxPixels: Long,
    val maxSide: Int,
    val compressionQuality: Int,
    val originalsAllowed: Boolean,
)

/**
 * What the sheet offers. It is remembered on the phone, so the sheet is complete at once and also without a connection.
 *
 * @param collections the one with the newest addition first.
 * @param rules `null` until the server has answered once.
 * @param lastCollectionId of the last save; `null` stands for Unsorted.
 */
data class SaveChoices(
    val collections: List<SaveCollection> = emptyList(),
    val rules: SaveRules? = null,
    val lastCollectionId: String? = null,
    val lastQuality: SaveQuality = SaveQuality.COMPRESSED,
)

/** Whether the server can be asked right now. */
enum class SaveServer {
    /** Being found out. */
    UNKNOWN,
    ANSWERS,
    UNREACHABLE,

    /** The session has ended; the images wait until the user signs in again. */
    SIGNED_OUT,
}
