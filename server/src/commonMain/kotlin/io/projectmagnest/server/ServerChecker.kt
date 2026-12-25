package io.projectmagnest.server

/** Finds out what is at an address the user typed, before anything opens and before a secret is sent (MOB-CONN-1). */
interface ServerChecker {
    suspend fun check(typed: String): ServerCheck

    /**
     * Whether the server at [address] proves right now that it holds [identityKey]. For the one secret that is sent before the server is
     * the app's server: the network may have changed while the user was signing in.
     */
    suspend fun proves(address: ServerAddress, identityKey: String): Boolean
}

/** The answer. Every value but [Ready] is a reason not to open the sign-in page. */
sealed interface ServerCheck {

    /**
     * A Magnest server that proved it holds [identityKey].
     *
     * @param identityKey the server's public key as the server writes it, to be pinned when the user signs in.
     */
    data class Ready(val address: ServerAddress, val identityKey: String) : ServerCheck

    data object InvalidAddress : ServerCheck

    /** `http://` for an address on the internet. Nothing was sent. */
    data object NeedsHttps : ServerCheck

    /** [address] is in the home network, which the app may not reach yet. Nothing was sent (MOB-CONN-4). */
    data class HomeNetworkNotAllowed(val address: ServerAddress) : ServerCheck

    data object NoAnswer : ServerCheck

    /** Something answers, but it is not Magnest. */
    data object NotMagnest : ServerCheck

    data class BadCertificate(val problem: CertificateProblem) : ServerCheck

    data object SetupNotFinished : ServerCheck

    /** A public server that was asked over plain HTTP: it refuses signing in there. */
    data object UseHttpsAddress : ServerCheck

    /** Its API does not know this app yet. */
    data object TooOld : ServerCheck
}

/** Why an HTTPS certificate was refused (MOB-CONN-3). There is no way to go on in spite of it. */
enum class CertificateProblem { NOT_TRUSTED, EXPIRED, OTHER_NAME }
