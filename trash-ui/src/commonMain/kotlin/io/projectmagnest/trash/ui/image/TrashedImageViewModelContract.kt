package io.projectmagnest.trash.ui.image

import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Instant

sealed interface TrashedImageBody {
    data object Loading : TrashedImageBody

    /** @param isAllowed `false`: this phone was connected without the permission to look at the trash. */
    data class Failure(val isAllowed: Boolean = true) : TrashedImageBody

    /** It was restored or deleted meanwhile. */
    data object Gone : TrashedImageBody

    /** @param collections where it returns to; empty for Unsorted. */
    data class Content(
        val title: String?,
        val smallUrl: String?,
        val mediumUrl: String?,
        val width: Int,
        val height: Int,
        val deletedAt: Instant,
        val purgeAt: Instant,
        val daysLeft: Int,
        val collections: List<String>,
    ) : TrashedImageBody
}

/** @param isClosed it is not in the trash any more, through this screen. */
data class TrashedImageUxState(
    val body: TrashedImageBody = TrashedImageBody.Loading,
    val canEdit: Boolean = false,
    val isBusy: Boolean = false,
    val isAsking: Boolean = false,
    val isClosed: Boolean = false,
    val contactTimes: Int = 0,
)

interface TrashedImageViewModelContract {
    val uiState: StateFlow<TrashedImageUxState>
    fun onRetry()
    fun onRestore()

    /** Asks first. */
    fun onDelete()
    fun onDeleteConfirmed()
    fun onDeleteDismissed()
}
