package io.projectmagnest.library.ui.screen

import io.projectmagnest.content.RunningCompression
import io.projectmagnest.editing.SelectionContract
import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.images.ui.ImageTile
import io.projectmagnest.libcommon.paging.PagingState

sealed interface LibraryUxState {
    data object Loading : LibraryUxState

    /**
     * There is nothing to show from this phone, and the server gives nothing.
     *
     * @param isAllowed `false`: this phone was connected without the permission to look at the library.
     * @param isWaitingForHidden there are kept images, but some of them may be hidden by now.
     */
    data class Failure(val isAllowed: Boolean = true, val isWaitingForHidden: Boolean = false) : LibraryUxState

    data class Empty(val isRefreshing: Boolean = false) : LibraryUxState

    /**
     * @param paging for the footer only.
     * @param isRefreshing the user pulled the list down.
     * @param hasRefreshFailed what is shown may be out of date, although the server is reached.
     * @param contactTimes changes when the server is reached again: previews that are missing are worth another try.
     */
    data class Content(
        val tiles: List<ImageTile>,
        val paging: PagingState<*, *> = PagingState<Nothing, Nothing>(),
        val isRefreshing: Boolean = false,
        val hasRefreshFailed: Boolean = false,
        val contactTimes: Int = 0,
    ) : LibraryUxState
}

interface LibraryViewModelContract {
    val uiState: StateFlow<LibraryUxState>

    /** The number at the mark in the app bar; 0: no mark. */
    val openUploads: StateFlow<Int>

    /** The server compresses images in the background. */
    val compressing: StateFlow<RunningCompression?>

    /** Selecting several images, and what can be done with them. */
    val selection: SelectionContract

    fun onRefresh()

    /** From the full failure, the footer and the message about a failed refresh. */
    fun onRetry()
    fun onNoticeDismissed()

    /** The user opens one of the images: called before the navigation. */
    fun onOpen()
    fun onLastVisibleIndex(index: Int)
}
