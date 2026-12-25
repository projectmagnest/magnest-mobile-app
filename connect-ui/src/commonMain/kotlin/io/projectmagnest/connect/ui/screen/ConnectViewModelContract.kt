package io.projectmagnest.connect.ui.screen

import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.connect.domain.ConnectProblem

/** How the last sign-in ended when it did not connect. Shown as a message, because nothing is wrong with the address. */
enum class ConnectNotice { Cancelled, Failed, NoBrowser }

/** At most one of [problem] and [notice] is set. The address always stays in the field. */
data class ConnectUxState(
    val address: String = "",
    val isBusy: Boolean = false,
    val problem: ConnectProblem? = null,
    val notice: ConnectNotice? = null,
) {
    val canConnect: Boolean get() = address.isNotBlank() && !isBusy
}

interface ConnectViewModelContract {

    interface UiCallbacks {
        /** Returns `false` when the phone has no browser. */
        fun openSignInPage(url: String): Boolean
        fun openConnected()
    }

    val uiState: StateFlow<ConnectUxState>
    var uiCallbacks: UiCallbacks?

    fun onAddressChanged(address: String)
    fun onConnect()

    /** The screen is in front again, possibly because the user closed the browser tab. */
    fun onResumed()
}
