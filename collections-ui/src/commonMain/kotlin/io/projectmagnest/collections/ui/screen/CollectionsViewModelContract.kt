package io.projectmagnest.collections.ui.screen

import io.projectmagnest.libcommon.paging.PagingState
import kotlinx.coroutines.flow.StateFlow

/**
 * @param id `null` for Unsorted.
 * @param name empty for Unsorted: the screen has the word.
 * @param previewUrls at most four.
 */
data class CollectionCard(val id: String?, val name: String, val imageCount: Int, val previewUrls: List<String?>)

sealed interface CollectionsUxState {
    data object Loading : CollectionsUxState

    /**
     * Nothing was ever kept on this phone, and the server gives nothing.
     *
     * @param isAllowed `false`: this phone was connected without the permission to look at collections.
     */
    data class Failure(val isAllowed: Boolean = true) : CollectionsUxState

    /**
     * @param isEmpty there is nothing but Unsorted.
     * @param paging for the footer only.
     * @param isRefreshing the user pulled the list down.
     * @param hasRefreshFailed what is shown may be out of date, although the server is reached.
     * @param contactTimes changes when the server is reached again: previews that are missing are worth another try.
     */
    data class Content(
        val cards: List<CollectionCard>,
        val isEmpty: Boolean = false,
        val paging: PagingState<*, *> = PagingState<Nothing, Nothing>(),
        val isRefreshing: Boolean = false,
        val hasRefreshFailed: Boolean = false,
        val contactTimes: Int = 0,
    ) : CollectionsUxState
}

interface CollectionsViewModelContract {
    val uiState: StateFlow<CollectionsUxState>

    fun onRefresh()

    /** From the full failure, the footer and the message about a failed refresh. */
    fun onRetry()
    fun onNoticeDismissed()
    fun onLastVisibleIndex(index: Int)
}
