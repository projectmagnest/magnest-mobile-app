package io.projectmagnest.server

import io.projectmagnest.network.server.Server

/** Where the app stands with its server. Published by [ServerManager.connection]. */
sealed interface ServerConnection {

    /** What is stored has not been read yet. */
    data object Starting : ServerConnection

    /** No server is connected: the user has to enter an address. */
    data object NoServer : ServerConnection

    /** The addresses are being tried. */
    data object Checking : ServerConnection

    /**
     * The server proved its identity at [address], in the network the phone is in now. Not a data class: every proof is one of its
     * own, and requests that rely on an older one end. The gate accepts only the one it published itself.
     *
     * @param skipped the addresses before this one, with the reason they did not work.
     */
    class Connected(val address: ServerAddress, internal val server: Server, val skipped: List<AddressAttempt> = emptyList()) :
        ServerConnection

    /**
     * No address works.
     *
     * @param offline there is no network at all, so nothing was tried.
     * @param attempts every address that was tried, in order, with the reason it did not work.
     */
    data class Unreachable(val offline: Boolean, val attempts: List<AddressAttempt>) : ServerConnection
}

data class AddressAttempt(val address: ServerAddress, val failure: AddressFailure)

sealed interface AddressFailure {
    data object NoAnswer : AddressFailure

    /** A home address, and the user did not allow the app to reach the home network. It was not tried (MOB-CONN-4). */
    data object HomeNetworkNotAllowed : AddressFailure

    /** A Tailscale address, and Tailscale is not connected on this phone. */
    data object TailscaleOff : AddressFailure

    /** Another device or another Magnest server. It got neither the token nor an image. */
    data object OtherServer : AddressFailure

    data class BadCertificate(val problem: CertificateProblem) : AddressFailure
}
