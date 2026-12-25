package io.projectmagnest.connect.ui.screen

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.connect.domain.ConnectInteractor
import io.projectmagnest.connect.domain.ConnectedServer
import io.projectmagnest.connect.domain.FinishResult
import io.projectmagnest.connect.domain.StartResult

class FakeConnectInteractor : ConnectInteractor {

    override val signInReturn = MutableStateFlow<String?>(null)
    override val connectedServer = MutableStateFlow<ConnectedServer?>(null)

    var known: String? = null
    var start: StartResult = StartResult.OpenPage("http://nas/connect")
    var finish = FinishResult.Connected

    /** Holds [startSignIn] back, to look at the screen while it runs. */
    var gate: CompletableDeferred<Unit>? = null
    val otherUser = mutableListOf<String>()
    val typed = mutableListOf<String>()

    override suspend fun knownAddress() = known

    override suspend fun startSignIn(typedAddress: String): StartResult {
        typed += typedAddress
        gate?.await()
        return start
    }

    override suspend fun finishSignIn(): FinishResult {
        signInReturn.value = null
        return finish
    }

    override suspend fun confirmOtherUser(): FinishResult {
        otherUser += "confirmed"
        return FinishResult.Connected
    }

    override fun declineOtherUser() {
        otherUser += "declined"
    }
}
