package io.projectmagnest.content

/** What the user wrote about an image. Empty means none. */
data class ImageTexts(val title: String = "", val description: String = "") {

    /** As the server stores them. */
    fun trimmed() = ImageTexts(title.trim(), description.trim())

    operator fun get(field: TextField): String = when (field) {
        TextField.TITLE -> title
        TextField.DESCRIPTION -> description
    }

    fun with(field: TextField, text: String): ImageTexts = when (field) {
        TextField.TITLE -> copy(title = text)
        TextField.DESCRIPTION -> copy(description = text)
    }
}

/** @param limit in characters as the server counts them, see [characterCount]. */
enum class TextField(val limit: Int) {
    TITLE(200),
    DESCRIPTION(2000),
    ;

    fun isTooLong(text: String): Boolean = text.trim().characterCount() > limit
}

/** Characters as the server counts them: an emoji is one, although it takes two places in a [String]. */
fun String.characterCount(): Int = length - indices.count { it > 0 && this[it].isLowSurrogate() && this[it - 1].isHighSurrogate() }

val ImageDetails.texts: ImageTexts get() = ImageTexts(image.title.orEmpty(), description.orEmpty())

/** What became of texts that were to be saved. Only [Saved] changed anything on the server for certain. */
sealed interface SaveTextsResult {
    /** @param details as they are now. A text that was changed elsewhere meanwhile is in them, too. */
    data class Saved(val details: ImageDetails) : SaveTextsResult

    /** The same text was changed elsewhere since the user started. Nothing was saved. */
    data class Conflict(val fields: Set<TextField>, val theirs: ImageTexts) : SaveTextsResult
    data object InTrash : SaveTextsResult
    data object Gone : SaveTextsResult

    /** @param isKnown `false`: the answer was lost and the server cannot be asked. The texts may have been saved. */
    data class Failed(val failure: ListFailure, val isKnown: Boolean = true) : SaveTextsResult
}

interface ImageEditor {

    /**
     * Saves what the user changed, and only that: a text that was changed elsewhere meanwhile stays.
     *
     * @param base what the user started from, as the server gave it.
     */
    suspend fun saveTexts(id: String, base: ImageTexts, mine: ImageTexts): SaveTextsResult

    /** After an unknown outcome: what the server has now. Changes nothing. */
    suspend fun checkTexts(id: String, mine: ImageTexts): SaveTextsResult

    /** Moves images to the trash. Doing it again does no harm. Returns why it failed, or `null`. */
    suspend fun trash(ids: List<String>): EditFailure?

    /** Takes images out of the trash, back to where they were. Doing it again does no harm. Returns why it failed, or `null`. */
    suspend fun restore(ids: List<String>): EditFailure?

    /** Of one image: in how many collections it is. Of several: how many of them are in one. `null` when the server cannot be asked. */
    suspend fun countInCollections(ids: List<String>): Int?

    /** Compressing it is not suggested any more. Doing it again does no harm. Returns why it failed, or `null`. */
    suspend fun keepOriginal(id: String): EditFailure?

    /** After an unknown outcome. `null` when the server cannot be asked. */
    suspend fun isInTrash(id: String): Boolean?
}
