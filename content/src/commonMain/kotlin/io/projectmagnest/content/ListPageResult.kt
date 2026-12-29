package io.projectmagnest.content

import io.projectmagnest.libcommon.paging.Page
import io.projectmagnest.libcommon.paging.PageLoadOutcome

/** One page of a list of the server. */
sealed interface ListPageResult<out T> {
    /** @param next where the following page starts; `null` after the last one. */
    data class Loaded<T>(val items: List<T>, val next: String?) : ListPageResult<T>

    /** The server no longer knows the position: load the list from its start. */
    data object CursorExpired : ListPageResult<Nothing>

    data class Failed(val failure: ListFailure) : ListPageResult<Nothing>
}

enum class ListFailure {
    /** Nothing is known: no connection, or trouble on the server. Trying again may help. */
    Unavailable,

    /** The host reacts to the end of a session, the screen does not (DATA-18). */
    SessionExpired,

    /** This phone was connected without the permission to look at the library. The session goes on. */
    NotAllowed,

    /** The collection does not exist any more, or never did. */
    Gone,

    /** The section does not exist any more. Its collection does. */
    SectionGone,
}

/** For a [LiveList]. */
fun <T> ListPageResult<T>.toOutcome(): PageLoadOutcome<String, T, ListFailure> = when (this) {
    is ListPageResult.Loaded -> PageLoadOutcome.Loaded(Page(items, next))
    ListPageResult.CursorExpired -> PageLoadOutcome.PositionRejected(ListFailure.Unavailable)
    is ListPageResult.Failed -> PageLoadOutcome.Failed(failure)
}
