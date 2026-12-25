package io.projectmagnest.library.ui.screen

import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.libcommon.paging.PagingState

/** @param aspectRatio width by height, already limited to what the grid shows. */
data class LibraryTile(
    val id: String,
    val previewUrl: String?,
    val aspectRatio: Float,
    val title: String? = null,
    val animatedFormat: String? = null,
)

sealed interface LibraryUxState {
    data object Loading : LibraryUxState

    /** Nothing was ever kept on this phone, and the server gives nothing. */
    data object Failure : LibraryUxState

    data class Empty(val isRefreshing: Boolean = false) : LibraryUxState

    /**
     * @param paging for the footer only.
     * @param isRefreshing the user pulled the list down.
     * @param hasRefreshFailed what is shown may be out of date, although the server is reached.
     * @param contactTimes changes when the server is reached again: previews that are missing are worth another try.
     */
    data class Content(
        val tiles: List<LibraryTile>,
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

    fun onRefresh()

    /** From the full failure, the footer and the message about a failed refresh. */
    fun onRetry()
    fun onNoticeDismissed()
    fun onLastVisibleIndex(index: Int)
}
