package io.projectmagnest.shared.message

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.server.AddressFailure
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.server.Tailscale
import io.projectmagnest.server.TailscaleHelp
import io.projectmagnest.server.di.ServerScope

/** What the host tells the user about the server and the session, above the content that stays usable. */
internal sealed interface HostMessage {

    /** The phone has no network. */
    data object Offline : HostMessage

    data object ServerNotReached : HostMessage

    /** The server has a Tailscale address, and Tailscale is not connected. The next three are the steps to get it back (MOB-CONN-7). */
    data object TailscaleOff : HostMessage
    data object TailscaleWaiting : HostMessage
    data object TailscaleNeedsUser : HostMessage
    data object TailscaleMissing : HostMessage

    /** @param address the home address that was not tried, because the user has not allowed the app to reach the home network. */
    data class HomeNetworkNeeded(val address: String) : HostMessage

    /** Goes away by itself. */
    data object ConnectedAgain : HostMessage

    data object SignInAgain : HostMessage
}

/**
 * At most one message at a time. A server out of reach comes first: without it, signing in is not possible either.
 *
 * It outlives screens and activities, so "connected again" is also said when the server came back while no screen was there.
 */
@Inject
@SingleIn(AppScope::class)
internal class HostMessages(
    servers: ServerManager,
    auth: AuthManager,
    private val tailscale: Tailscale,
    @ServerScope scope: CoroutineScope,
) {
    val current: StateFlow<HostMessage?> = combine(servers.connection.toMessages(), auth.authState, tailscale.help) { lost, session, help ->
        val server = lost?.with(help)
        val hasEnded = session is AuthState.Unauthenticated && session.isEnded
        if (hasEnded && (server == null || server == HostMessage.ConnectedAgain)) HostMessage.SignInAgain else server
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private fun HostMessage.with(help: TailscaleHelp): HostMessage = when {
        this == HostMessage.Offline || this == HostMessage.ConnectedAgain -> this
        help == TailscaleHelp.Waiting -> HostMessage.TailscaleWaiting
        help == TailscaleHelp.NeedsUser && this == HostMessage.TailscaleOff -> HostMessage.TailscaleNeedsUser
        else -> this
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun Flow<ServerConnection>.toMessages(): Flow<HostMessage?> {
        var wasLost = false
        return transformLatest { connection ->
            when (connection) {
                // Nothing is known yet: whatever is shown stays, so that no message flickers.
                ServerConnection.Starting, ServerConnection.Checking -> Unit
                ServerConnection.NoServer -> {
                    wasLost = false
                    emit(null)
                }
                is ServerConnection.Unreachable -> {
                    wasLost = true
                    emit(connection.toMessage())
                }
                is ServerConnection.Connected -> {
                    // A network that just came back is reported several times, each with a new proof: the good news outlasts them.
                    if (wasLost) {
                        emit(HostMessage.ConnectedAgain)
                        delay(CONNECTED_AGAIN_MILLIS)
                        wasLost = false
                    }
                    emit(null)
                }
            }
        }.onStart { emit(null) }
    }

    private fun ServerConnection.Unreachable.toMessage(): HostMessage {
        if (offline) return HostMessage.Offline
        // Before the home network: who refused it on purpose reaches the server through Tailscale.
        if (attempts.any { it.failure == AddressFailure.TailscaleOff }) {
            return if (tailscale.isInstalled()) HostMessage.TailscaleOff else HostMessage.TailscaleMissing
        }
        val blocked = attempts.firstOrNull { it.failure == AddressFailure.HomeNetworkNotAllowed }
        return if (blocked == null) HostMessage.ServerNotReached else HostMessage.HomeNetworkNeeded(blocked.address.label)
    }

    internal companion object {
        const val CONNECTED_AGAIN_MILLIS = 4_000L
    }
}
