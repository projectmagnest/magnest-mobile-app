package io.projectmagnest.connectivity.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import io.projectmagnest.connectivity.NetworkState
import io.projectmagnest.connectivity.NetworkStateWatch
import io.projectmagnest.connectivity.di.ConnectivityScope
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider

/**
 * Default [NetworkStateWatch]: one coroutine combines the [ConnectivityMonitor], the current server and the [ServerHealthProbe].
 *
 * - Three triggers (the link changed, the server changed, [flush]) go through one `collectLatest`, so a newer trigger **cancels** a
 *   probe in flight instead of letting a stale answer land after a fresh one.
 * - No link → OFFLINE without a probe, once it lasted [LINK_LOSS_SETTLE_MILLIS]. Between two networks, for instance when a VPN turns
 *   off, there is a moment without any; reporting it would show "offline" and "restored" for nothing. No server selected → UNKNOWN, without a
 *   probe.
 * - Otherwise the state moves only on a **completed** probe, which is what lets [flush] keep the current value until the new answer.
 *   The one exception is a switch to another server: what was known about the old one says nothing about it (KMP-04).
 * - No polling. The platform reports link changes; [flush] covers the rest.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultNetworkStateWatch internal constructor(
    monitor: ConnectivityMonitor,
    servers: ServerProvider,
    private val probe: ServerHealthProbe,
    @ConnectivityScope scope: CoroutineScope,
) : NetworkStateWatch {

    private val logTag = logTag()
    private val state = MutableStateFlow(NetworkState.UNKNOWN)
    override val networkState: StateFlow<NetworkState> = state.asStateFlow()

    /** Counts the calls of [flush]. A state, not a stream: a burst collapses into one change. */
    private val flushes = MutableStateFlow(0)

    /** The server [state] is about. Touched by the one collector only. */
    private var probedServerId: String? = null

    init {
        scope.launch {
            combine(monitor.linkStatus, servers.current, flushes) { link, server, _ -> link to server }
                .collectLatest { (link, server) -> check(link, server) }
        }
    }

    override fun flush() = flushes.update { it + 1 }

    private suspend fun check(link: LinkStatus, server: Server?) {
        val sameServer = server?.id == probedServerId
        probedServerId = server?.id
        when {
            !link.connected -> {
                delay(LINK_LOSS_SETTLE_MILLIS)
                publish(NetworkStateResolver.resolve(connected = false, serverReachable = null))
            }
            server == null -> publish(NetworkState.UNKNOWN)
            else -> {
                if (!sameServer) publish(NetworkState.UNKNOWN)
                publish(NetworkStateResolver.resolve(connected = true, serverReachable = probe.isReachable(server)))
            }
        }
    }

    private fun publish(new: NetworkState) {
        if (state.value != new) Reporter.debug("network state: ${state.value} -> $new", where = logTag)
        state.value = new
    }

    companion object {
        const val LINK_LOSS_SETTLE_MILLIS = 500L
    }
}
