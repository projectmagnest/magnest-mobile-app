package io.projectmagnest.collections.ui.screen

import io.projectmagnest.libcommon.paging.PagingState
import io.projectmagnest.collections.ui.form.CollectionForm
import io.projectmagnest.collections.ui.form.CollectionFormIntents
import kotlinx.coroutines.flow.StateFlow

/**
 * @param id `null` for Unsorted.
 * @param name empty for Unsorted: the screen has the word.
 * @param previewUrls at most four.
 * @param isHidden from the library.
 */
data class CollectionCard(
    val id: String?,
    val name: String,
    val imageCount: Int,
    val previewUrls: List<String?>,
    val isHidden: Boolean = false,
)

sealed interface CollectionsBody {
    data object Loading : CollectionsBody

    /**
     * Nothing was ever kept on this phone, and the server gives nothing.
     *
     * @param isAllowed `false`: this phone was connected without the permission to look at collections.
     */
    data class Failure(val isAllowed: Boolean = true) : CollectionsBody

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
    ) : CollectionsBody
}

/**
 * @param canCreate a new collection needs the server.
 * @param isOffline why it cannot be created; not while the app is still looking for the server.
 * @param form for a new collection, while it is open.
 */
data class CollectionsUxState(
    val body: CollectionsBody = CollectionsBody.Loading,
    val canCreate: Boolean = false,
    val form: CollectionForm? = null,
    val isOffline: Boolean = false,
)

interface CollectionsViewModelContract : CollectionFormIntents {
    val uiState: StateFlow<CollectionsUxState>

    fun onRefresh()

    /** From the full failure, the footer and the message about a failed refresh. */
    fun onRetry()
    fun onNoticeDismissed()
    fun onNewCollection()
    fun onLastVisibleIndex(index: Int)
}
