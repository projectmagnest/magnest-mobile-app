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
    /** Signed in as somebody else than before: may the previous user's library on this phone be deleted? */
    val asksOtherUser: Boolean = false,
) {
    val canConnect: Boolean get() = address.isNotBlank() && !isBusy
}

interface ConnectViewModelContract {

    interface UiCallbacks {
        /** Returns `false` when the phone has no browser. */
        fun openSignInPage(url: String): Boolean
        fun openConnected()

        /** Explains why the app has to reach the home network, and asks for it. */
        fun openHomeNetwork(address: String)
    }

    val uiState: StateFlow<ConnectUxState>
    var uiCallbacks: UiCallbacks?

    fun onAddressChanged(address: String)
    fun onConnect()

    /** The user already said that they want to sign in to the known server. Starts once, also when the screen is created again. */
    fun onSignInAgain()

    fun onOtherUserConfirmed()
    fun onOtherUserDeclined()

    /** The user allowed the home network for [address]: connecting goes on without another tap. */
    fun onHomeNetworkAllowed(address: String)

    /** The screen is in front again, possibly because the user closed the browser tab. */
    fun onResumed()
}
