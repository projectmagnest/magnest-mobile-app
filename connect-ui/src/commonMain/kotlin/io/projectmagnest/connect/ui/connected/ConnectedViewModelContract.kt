package io.projectmagnest.connect.ui.connected

import kotlinx.coroutines.flow.StateFlow

/** @param server the host in use: a server has no name of its own. */
data class ConnectedUxState(
    val server: String = "",
    val userName: String = "",
    val address: String = "",
    val showsHomeHint: Boolean = false,
)

interface ConnectedViewModelContract {
    val uiState: StateFlow<ConnectedUxState>

    /** "Not now" on the hint about addresses that work only at home. */
    fun onHintDismissed()
}
