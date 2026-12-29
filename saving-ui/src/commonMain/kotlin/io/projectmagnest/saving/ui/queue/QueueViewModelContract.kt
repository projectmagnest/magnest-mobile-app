package io.projectmagnest.saving.ui.queue

import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.images.ui.ImageArea
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.saving.ui.sheet.ImageProblem
import io.projectmagnest.uploadqueue.UploadProblem
import kotlin.time.Instant

/** @param collection `null` for Unsorted. @param section `null` for none. @param screenshot `null` for an ordinary image. @param area what of [picture] is saved; `null`: all. */
data class QueueRow(
    val id: String,
    val picture: String?,
    val collection: String?,
    val state: QueueRowState,
    val screenshot: Screenshot? = null,
    val area: ImageArea? = null,
    val section: String? = null,
)

sealed interface QueueRowState {
    data class Uploading(val percent: Int) : QueueRowState
    data object Waiting : QueueRowState
    data object WaitingForServer : QueueRowState
    data object WaitingForWifi : QueueRowState
    data object WaitingForSignIn : QueueRowState

    /** @param collectionId of a hidden image: it is opened in there. */
    data class AlreadySaved(val itemId: String, val collectionId: String? = null) : QueueRowState

    /** @param limit the exact numbers, when they are known. */
    data class Failed(val problem: UploadProblem, val limit: ImageProblem?) : QueueRowState

    /** @param missingCollection the one the user chose, if it was deleted. @param missingSection the same, if only that is gone. */
    data class Finished(
        val at: Instant,
        val itemId: String?,
        val missingCollection: String?,
        val missingSection: String? = null,
    ) : QueueRowState {
        /** Not where the user wanted it: worth a look. */
        val isElsewhere: Boolean get() = missingCollection != null || missingSection != null
    }
}

/**
 * @param isLoading the queue is being read; an empty screen says something else.
 * @param open what is being sent, then what waits, then what needs the user.
 * @param finished the newest first.
 */
data class QueueUxState(
    val isLoading: Boolean = true,
    val open: List<QueueRow> = emptyList(),
    val finished: List<QueueRow> = emptyList(),
) {
    val waitsForServer: Boolean get() = open.any { it.state == QueueRowState.WaitingForServer }
}

interface QueueViewModelContract {
    val uiState: StateFlow<QueueUxState>

    /** Whether the user sees the screen. */
    fun onShown(isShown: Boolean)
    fun onRetryNow()
    fun onRetry(id: String)
    fun onSaveAnyway(id: String)
    fun onDelete(id: String)
}
