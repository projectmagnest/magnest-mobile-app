package io.projectmagnest.saving.ui.screen

import kotlinx.coroutines.flow.StateFlow

/** The one transient message slot of the screen. The newest notice replaces the previous one. */
enum class SavingNotice {
    RefreshFailed,
}

/**
 * What the screen renders. **Plain data, no resources**: the composable resolves strings, so previews feed this
 * directly and the ViewModel is tested without a device.
 */
sealed interface SavingUxState {
    data object Loading : SavingUxState

    data class Content(
        val itemCount: Int,
        val isRefreshing: Boolean = false,
        val notice: SavingNotice? = null,
    ) : SavingUxState {
        val isEmpty: Boolean get() = itemCount == 0
    }

    /** Nothing to show and the load failed: the body becomes a failure state with a retry. */
    data object Failure : SavingUxState
}

/**
 * The screen's whole surface: state out, intents in, navigation through [uiCallbacks].
 *
 * The ViewModel never touches the `NavController`; it calls [UiCallbacks], which the screen wires to the
 * lambdas `registerGraph` supplies.
 */
interface SavingViewModelContract {

    interface UiCallbacks {
        fun goBack()
    }

    val uiState: StateFlow<SavingUxState>
    var uiCallbacks: UiCallbacks?

    fun onRetry()
    fun onRefresh()
    fun onNoticeDismissed()
    fun onBackRequested()
}
