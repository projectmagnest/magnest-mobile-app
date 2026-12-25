package io.projectmagnest.connectivity.support

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.connectivity.NetworkState
import io.projectmagnest.connectivity.NetworkStateWatch
import io.projectmagnest.connectivity.internal.ConnectivityMonitor
import io.projectmagnest.connectivity.internal.LinkStatus
import io.projectmagnest.connectivity.internal.ServerHealthProbe
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider

/** [ConnectivityMonitor] the test drives with [set]; replays the last link to a late collector, as the platforms do. */
class FakeConnectivityMonitor : ConnectivityMonitor {
    private val flow = MutableSharedFlow<LinkStatus>(replay = 1)
    override val linkStatus: Flow<LinkStatus> = flow

    suspend fun set(link: LinkStatus) = flow.emit(link)
}

/** Scriptable [ServerHealthProbe]: [reachable] answers, [asked] records, [gate] holds a probe in flight. */
class FakeServerHealthProbe : ServerHealthProbe {
    var reachable = true
    val asked = mutableListOf<Server>()
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun isReachable(server: Server): Boolean {
        asked += server
        gate?.await()
        return reachable
    }
}

class FakeServerProvider(server: Server?) : ServerProvider {
    override val current = MutableStateFlow(server)
}

class FakeAppForegroundWatch : AppForegroundWatch {
    override val isForeground = MutableStateFlow(false)
}

/** [NetworkStateWatch] whose state the test sets; counts [flush] calls. */
class FakeNetworkStateWatch : NetworkStateWatch {
    override val networkState = MutableStateFlow(NetworkState.UNKNOWN)
    var flushes = 0
        private set

    override fun flush() {
        flushes++
    }
}
