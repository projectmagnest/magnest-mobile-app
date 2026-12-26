package io.projectmagnest.collections.ui.collection

import io.projectmagnest.images.ui.ImageTile
import io.projectmagnest.libcommon.paging.PagingState
import kotlinx.coroutines.flow.StateFlow

/** What is known about the collection itself. For Unsorted only the number counts. */
data class CollectionHeader(val name: String, val imageCount: Int, val description: String?)

sealed interface CollectionBody {
    data object Loading : CollectionBody

    /** @param isAllowed `false`: this phone was connected without the permission to look at collections. */
    data class Failure(val isAllowed: Boolean = true) : CollectionBody

    /** The collection was deleted meanwhile. */
    data object Gone : CollectionBody

    data class Empty(val isRefreshing: Boolean = false) : CollectionBody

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
    ) : CollectionBody
}

/**
 * @param id `null` for Unsorted.
 * @param header `null` until something is known, from the phone or the server.
 */
data class CollectionUxState(val id: String?, val header: CollectionHeader? = null, val body: CollectionBody = CollectionBody.Loading)

interface CollectionViewModelContract {
    val uiState: StateFlow<CollectionUxState>

    fun onRefresh()

    /** From the full failure, the footer and the message about a failed refresh. */
    fun onRetry()
    fun onNoticeDismissed()

    /** The user opens one of the images: called before the navigation. */
    fun onOpen()
    fun onLastVisibleIndex(index: Int)
}
