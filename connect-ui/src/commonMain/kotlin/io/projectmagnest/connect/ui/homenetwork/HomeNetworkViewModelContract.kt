package io.projectmagnest.connect.ui.homenetwork

import kotlinx.coroutines.flow.StateFlow

sealed interface HomeNetworkUxState {
    data object Loading : HomeNetworkUxState

    /** Before Android asks: why it does. */
    data object Explanation : HomeNetworkUxState

    /** @param address the one that cannot work, as people write it. */
    data class Refused(val address: String) : HomeNetworkUxState
}

interface HomeNetworkViewModelContract {

    interface UiCallbacks {
        /** The home network is allowed, so [address] can be used. Called once. */
        fun onAllowed(address: String)
    }

    val uiState: StateFlow<HomeNetworkUxState>
    var uiCallbacks: UiCallbacks?

    /** The user answered Android's question, either way. */
    fun onAnswered()

    /** The screen is in front again, possibly after a visit to the phone's settings. */
    fun onResumed()
}
