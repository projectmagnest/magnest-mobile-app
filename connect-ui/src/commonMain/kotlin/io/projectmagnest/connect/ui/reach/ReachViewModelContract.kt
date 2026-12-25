package io.projectmagnest.connect.ui.reach

import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.connect.domain.TriedAddress

/** @param tried the last complete round; it stays while the addresses are tried again. */
data class ReachUxState(
    val tried: List<TriedAddress> = emptyList(),
    val isChecking: Boolean = false,
    val canTurnOnTailscale: Boolean = false,
)

interface ReachViewModelContract {

    interface UiCallbacks {
        /** The server is reached, or Tailscale was asked to connect: the library tells the rest. */
        fun close()
    }

    val uiState: StateFlow<ReachUxState>
    var uiCallbacks: UiCallbacks?

    fun onTryAgain()
    fun onTurnOnTailscale()
}
