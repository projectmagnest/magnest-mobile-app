package io.projectmagnest.trash.ui.screen

import io.projectmagnest.content.TrashSummary
import io.projectmagnest.editing.SelectingContract
import io.projectmagnest.images.ui.ImageTile
import io.projectmagnest.libcommon.paging.PagingState
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Instant

enum class TrashTab { Images, Collections }

/**
 * @param imageCount images that are not in the trash; [previewUrls] are of some of them.
 * @param imagesTrashedWithIt they come back together with it.
 */
data class TrashedCard(
    val id: String,
    val name: String,
    val imageCount: Int,
    val previewUrls: List<String?>,
    val deletedAt: Instant,
    val daysLeft: Int,
    val isHidden: Boolean = false,
    val imagesTrashedWithIt: Int = 0,
)

sealed interface TrashRows {
    /** @param daysLeft by the image's id. */
    data class Images(val tiles: List<ImageTile>, val daysLeft: Map<String, Int>) : TrashRows
    data class Collections(val cards: List<TrashedCard>) : TrashRows
}

sealed interface TrashBody {
    data object Loading : TrashBody

    /** @param isAllowed `false`: this phone was connected without the permission to look at the trash. */
    data class Failure(val isAllowed: Boolean = true) : TrashBody

    /** @param isAll nothing on the other tab either. */
    data class Empty(val isAll: Boolean, val isRefreshing: Boolean = false) : TrashBody

    /** See `LibraryUxState.Content`. */
    data class Content(
        val rows: TrashRows,
        val paging: PagingState<*, *> = PagingState<Nothing, Nothing>(),
        val isRefreshing: Boolean = false,
        val hasRefreshFailed: Boolean = false,
        val contactTimes: Int = 0,
    ) : TrashBody
}

/** Asked before something is deleted for good. */
sealed interface DeleteQuestion {
    data class Images(val count: Int) : DeleteQuestion
    data class Collection(val name: String, val isHidden: Boolean = false) : DeleteQuestion
    data class Everything(val summary: TrashSummary) : DeleteQuestion
}

/**
 * @param summary how long things are kept, and the numbers; `null` until the server has said.
 * @param opened the collection the user tapped.
 * @param isEmptying it may take a while, and goes on when the user leaves.
 */
data class TrashUxState(
    val tab: TrashTab = TrashTab.Images,
    val summary: TrashSummary? = null,
    val body: TrashBody = TrashBody.Loading,
    val canEdit: Boolean = false,
    val opened: TrashedCard? = null,
    val question: DeleteQuestion? = null,
    val isEmptying: Boolean = false,
) {
    val canEmpty: Boolean get() = canEdit && !isEmptying && summary?.isEmpty == false
}

interface TrashViewModelContract {
    val uiState: StateFlow<TrashUxState>
    val selection: SelectingContract

    fun onTab(tab: TrashTab)
    fun onRefresh()

    /** From the full failure, the footer and the message about a failed refresh. */
    fun onRetry()
    fun onNoticeDismissed()
    fun onLastVisibleIndex(index: Int)

    fun onRestoreSelected()
    fun onDeleteSelected()

    fun onCollection(id: String)
    fun onCollectionClosed()
    fun onRestoreCollection()
    fun onDeleteCollection()

    fun onEmpty()
    fun onConfirmed()
    fun onQuestionDismissed()
}
