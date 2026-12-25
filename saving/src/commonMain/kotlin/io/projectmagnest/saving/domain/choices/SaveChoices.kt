package io.projectmagnest.saving.domain.choices

import io.projectmagnest.uploadqueue.SaveQuality

data class SaveCollection(val id: String, val name: String)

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

sealed interface NewCollectionResult {
    data class Created(val collection: SaveCollection) : NewCollectionResult
    data class Refused(val reason: NameProblem) : NewCollectionResult

    /** No answer, or one that says nothing about the name. */
    data object Unavailable : NewCollectionResult
}

enum class NameProblem { EMPTY, TOO_LONG, TAKEN, RESERVED }

/** The rules of the server for a collection's name (CORE-COL-3), as far as the phone can check them. */
object CollectionName {
    const val MAX_LENGTH = 100
    private val RESERVED = setOf("unsorted", "magpie")

    fun problemOf(name: String): NameProblem? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> NameProblem.EMPTY
            trimmed.length > MAX_LENGTH -> NameProblem.TOO_LONG
            trimmed.lowercase() in RESERVED -> NameProblem.RESERVED
            else -> null
        }
    }
}
