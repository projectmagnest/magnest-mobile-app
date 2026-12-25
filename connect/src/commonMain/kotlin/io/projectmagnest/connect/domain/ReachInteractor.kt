package io.projectmagnest.connect.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import io.projectmagnest.network.server.AddressKind
import io.projectmagnest.server.AddressAttempt
import io.projectmagnest.server.AddressFailure
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.server.Tailscale

enum class AddressPlace { HomeNetwork, Tailscale, Internet }

enum class TriedResult { NoAnswer, TailscaleOff, HomeNetworkNotAllowed, OtherServer, BadCertificate }

/** @param address as people write it. */
data class TriedAddress(val address: String, val place: AddressPlace, val result: TriedResult)

sealed interface ReachState {
    /** The addresses are being tried. */
    data object Checking : ReachState

    /** The server is reached, or there is none: nothing to explain. */
    data object Settled : ReachState

    /** @param tried in order; empty when the phone has no network. */
    data class Lost(val tried: List<TriedAddress>, val canTurnOnTailscale: Boolean) : ReachState
}

/** Why the server is out of reach, address by address (MOB-CONN-7). */
interface ReachInteractor {
    val state: Flow<ReachState>
    fun tryAgain()
    fun turnOnTailscale()
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultReachInteractor internal constructor(
    private val servers: ServerManager,
    private val tailscale: Tailscale,
) : ReachInteractor {

    override val state: Flow<ReachState> = servers.connection.map { connection ->
        when (connection) {
            ServerConnection.Starting, ServerConnection.Checking -> ReachState.Checking
            ServerConnection.NoServer, is ServerConnection.Connected -> ReachState.Settled
            is ServerConnection.Unreachable -> {
                val tried = connection.attempts.map { it.toTried() }
                ReachState.Lost(tried, tried.any { it.result == TriedResult.TailscaleOff } && tailscale.isInstalled())
            }
        }
    }

    override fun tryAgain() = servers.tryAgain()

    override fun turnOnTailscale() = tailscale.turnOn()
}

private fun AddressAttempt.toTried() = TriedAddress(
    address = address.label,
    place = when (address.kind) {
        AddressKind.HOME -> AddressPlace.HomeNetwork
        AddressKind.TAILSCALE -> AddressPlace.Tailscale
        AddressKind.INTERNET -> AddressPlace.Internet
    },
    result = when (failure) {
        AddressFailure.NoAnswer -> TriedResult.NoAnswer
        AddressFailure.TailscaleOff -> TriedResult.TailscaleOff
        AddressFailure.HomeNetworkNotAllowed -> TriedResult.HomeNetworkNotAllowed
        AddressFailure.OtherServer -> TriedResult.OtherServer
        is AddressFailure.BadCertificate -> TriedResult.BadCertificate
    },
)
