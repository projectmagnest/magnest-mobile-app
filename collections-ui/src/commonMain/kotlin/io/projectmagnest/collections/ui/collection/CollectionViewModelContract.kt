package io.projectmagnest.collections.ui.collection

import io.projectmagnest.editing.SelectionContract
import io.projectmagnest.images.ui.ImageTile
import io.projectmagnest.libcommon.paging.PagingState
import io.projectmagnest.collections.ui.form.CollectionForm
import io.projectmagnest.collections.ui.form.CollectionFormIntents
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
 * @param menu what can be done here; `null` while there is nothing to do it with.
 * @param form for its name and description, while it is open.
 * @param isTrashed this phone just moved it to the trash: the screen closes.
 */
data class CollectionUxState(
    val id: String?,
    val header: CollectionHeader? = null,
    val body: CollectionBody = CollectionBody.Loading,
    val menu: CollectionMenu? = null,
    val form: CollectionForm? = null,
    val isTrashed: Boolean = false,
)

/**
 * @param canChange `false`: the server is not reached.
 * @param canSelect there are images.
 * @param isCollection `false` for Unsorted, which can neither be changed nor deleted.
 */
data class CollectionMenu(val canChange: Boolean, val canSelect: Boolean = true, val isCollection: Boolean = true)

interface CollectionViewModelContract : CollectionFormIntents {
    val uiState: StateFlow<CollectionUxState>

    /** Selecting several images, and what can be done with them. */
    val selection: SelectionContract

    fun onRefresh()

    /** From the full failure, the footer and the message about a failed refresh. */
    fun onRetry()
    fun onNoticeDismissed()

    fun onEdit()

    /** At once, and it can be taken back: the app says so on every screen. */
    fun onMoveToTrash()

    /** The user opens one of the images: called before the navigation. */
    fun onOpen()
    fun onLastVisibleIndex(index: Int)
}
