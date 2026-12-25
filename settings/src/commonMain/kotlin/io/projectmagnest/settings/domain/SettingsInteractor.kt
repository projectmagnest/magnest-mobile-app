package io.projectmagnest.settings.domain

import kotlinx.coroutines.flow.Flow

enum class AddressPlace { HomeNetwork, Tailscale, Internet }

enum class AddressStatus {
    InUse,

    /** Not tried, because an earlier one answered, or it gave no answer. */
    Idle,

    /** Another device, or another Magnest server (MOB-CONN-6). */
    OtherServer,
    BadCertificate,
    HomeNetworkNotAllowed,
    TailscaleOff,
}

/**
 * @param id names the address in calls to [SettingsInteractor].
 * @param label as people write it.
 */
data class SettingsAddress(val id: String, val label: String, val place: AddressPlace, val status: AddressStatus)

/**
 * @param host of the address in use: a server has no name of its own.
 * @param userName `null` while nobody is signed in.
 * @param addresses in the order they are tried.
 * @param showsHomeHint all addresses work only at home, and the user has not dismissed the hint about it.
 */
data class ServerSettings(
    val host: String,
    val userName: String?,
    val addresses: List<SettingsAddress>,
    val showsHomeHint: Boolean,
)

/** Why an address was not added. */
enum class AddProblem {
    InvalidAddress,
    NeedsHttps,
    NoAnswer,
    NotMagnest,

    /** A Magnest server, but not the one the app is connected to (MOB-CONN-6). */
    OtherServer,
    AlreadyThere,
    UseHttpsAddress,
    CertificateNotTrusted,
    CertificateExpired,
    CertificateOtherName,
}

sealed interface AddResult {
    data object Added : AddResult
    data class Refused(val problem: AddProblem) : AddResult

    /** [address] is at home, and the app may not reach the home network yet (MOB-CONN-4). */
    data class NeedsHomeNetwork(val address: String) : AddResult
}

/** The only thing the settings ViewModel talks to. */
interface SettingsInteractor {

    /** `null` while no server is connected. */
    val server: Flow<ServerSettings?>

    /** Images in the upload queue that have not reached the server, also those that need the user. */
    val openUploads: Flow<Int>

    /** `null` until it was read (MOB-IMG-11). */
    val uploadsOnWifiOnly: Flow<Boolean?>
    suspend fun setUploadsOnWifiOnly(isOn: Boolean)

    /** Checks what the user typed and adds it as the last address, if the app's server answers there. Needs no new sign-in. */
    suspend fun addAddress(typed: String): AddResult

    /** The last address stays. */
    suspend fun removeAddress(id: String)

    /** @param by places towards the end; negative towards the start. */
    suspend fun moveAddress(id: String, by: Int)

    /** Hides the hint for this server for good. */
    suspend fun dismissHomeHint()

    /** Ends the access on the server too. The server's addresses stay, the upload queue is deleted (MOB-CONN-10). */
    suspend fun signOut()

    /** Signs out and forgets the server with all its addresses; the upload queue is deleted (MOB-CONN-10). */
    suspend fun changeServer()
}
