package io.projectmagnest.connect.ui.launch

import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.connect.domain.LaunchStatus

data class LaunchUxState(val status: LaunchStatus = LaunchStatus.Unknown)

interface LaunchViewModelContract {

    interface UiCallbacks {
        fun openContent()
        fun openConnect()
    }

    val uiState: StateFlow<LaunchUxState>
    var uiCallbacks: UiCallbacks?

    /** The artwork is on the screen: its time starts now. */
    fun onShown()
}
