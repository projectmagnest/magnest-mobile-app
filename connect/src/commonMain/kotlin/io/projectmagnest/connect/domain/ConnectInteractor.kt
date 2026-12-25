package io.projectmagnest.connect.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Why the sign-in page was not opened (MOB-CONN-1 to 3). */
enum class ConnectProblem {
    InvalidAddress,
    NeedsHttps,
    NoAnswer,
    NotMagnest,
    CertificateNotTrusted,
    CertificateExpired,
    CertificateOtherName,
    SetupNotFinished,
    UseHttpsAddress,
    ServerTooOld,
}

sealed interface StartResult {
    /** @param url the server's own page, to be opened in the browser. */
    data class OpenPage(val url: String) : StartResult
    data class Refused(val problem: ConnectProblem) : StartResult

    /** The server is at home, and the app may not reach the home network yet. See [HomeNetworkInteractor]. */
    data class NeedsHomeNetwork(val address: String) : StartResult
}

enum class FinishResult {
    Connected,

    /**
     * The session of another user ended on this phone, and that user's library is still here. Ask, then call
     * [ConnectInteractor.confirmOtherUser] or [ConnectInteractor.declineOtherUser].
     */
    OtherUser,

    /** The user chose "Cancel" on the server's page. */
    Cancelled,

    /** The server could not be reached any more, or did not accept the answer. */
    Failed,

    /** Not the answer to the sign-in that is running. Any app can send one. */
    NotOurs,
}

/** The server and the user the app is connected to, as shown to the user. */
data class ConnectedServer(val host: String, val address: String, val userName: String?, val onlyAtHome: Boolean)

/** The only thing the connect ViewModels talk to. */
interface ConnectInteractor {

    /** The address the browser came back with, until [finishSignIn] takes it. */
    val signInReturn: StateFlow<String?>

    /** `null` while no server is connected. */
    val connectedServer: Flow<ConnectedServer?>

    /** The address of the server the app knows already, so that signing in again needs no typing. */
    suspend fun knownAddress(): String?

    /** Checks the address the user typed and prepares the sign-in there. */
    suspend fun startSignIn(typedAddress: String): StartResult

    /** Ends the sign-in with what [signInReturn] holds. */
    suspend fun finishSignIn(): FinishResult

    /** After [FinishResult.OtherUser]: goes on as the new user. What the phone holds of the previous one is deleted. */
    suspend fun confirmOtherUser(): FinishResult

    /** After [FinishResult.OtherUser]: everything stays as it was. */
    fun declineOtherUser()
}
