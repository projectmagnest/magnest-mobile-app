package io.projectmagnest.content

/** A grid of images, in the order the server gives it: the newest first, in a collection by the date an image was added. */
sealed interface ImageGrid {
    data object Library : ImageGrid

    /** Every image that is in no collection. */
    data object Unsorted : ImageGrid

    data class Collection(val id: String) : ImageGrid
}

sealed interface ImagePageResult {
    /** @param next where the following page starts; `null` after the last one. */
    data class Loaded(val images: List<ServerImage>, val next: String?) : ImagePageResult

    /** The server no longer knows the position: load the list from its start. */
    data object CursorExpired : ImagePageResult

    /** The host reacts to the end of a session, the screen does not (DATA-18). */
    data object SessionExpired : ImagePageResult

    /** The collection does not exist any more, or never did. */
    data object GridGone : ImagePageResult

    /** This phone was connected without the permission to look at the library. The session goes on. */
    data object NotAllowed : ImagePageResult

    /** Nothing is known: no connection, or trouble on the server. Trying again may help. */
    data object Unavailable : ImagePageResult
}

interface ImageLists {
    suspend fun page(grid: ImageGrid, cursor: String?, size: Int): ImagePageResult
}
