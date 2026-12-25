package io.projectmagnest.connect.ui.screen

import kotlinx.coroutines.flow.StateFlow

/** The one transient message slot of the screen. The newest notice replaces the previous one. */
enum class ConnectNotice {
    RefreshFailed,
}

/**
 * What the screen renders. **Plain data, no resources**: the composable resolves strings, so previews feed this
 * directly and the ViewModel is tested without a device.
 */
sealed interface ConnectUxState {
    data object Loading : ConnectUxState

    data class Content(
        val itemCount: Int,
        val isRefreshing: Boolean = false,
        val notice: ConnectNotice? = null,
    ) : ConnectUxState {
        val isEmpty: Boolean get() = itemCount == 0
    }

    /** Nothing to show and the load failed: the body becomes a failure state with a retry. */
    data object Failure : ConnectUxState
}

/**
 * The screen's whole surface: state out, intents in, navigation through [uiCallbacks].
 *
 * The ViewModel never touches the `NavController`; it calls [UiCallbacks], which the screen wires to the
 * lambdas `registerGraph` supplies.
 */
interface ConnectViewModelContract {

    interface UiCallbacks {
        fun goBack()
    }

    val uiState: StateFlow<ConnectUxState>
    var uiCallbacks: UiCallbacks?

    fun onRetry()
    fun onRefresh()
    fun onNoticeDismissed()
    fun onBackRequested()
}
