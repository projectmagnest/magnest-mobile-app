package {{ROOT_PACKAGE}}.connectivity.support

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import {{ROOT_PACKAGE}}.connectivity.NetworkState
import {{ROOT_PACKAGE}}.connectivity.NetworkStateWatch
import {{ROOT_PACKAGE}}.connectivity.internal.ConnectivityMonitor
import {{ROOT_PACKAGE}}.connectivity.internal.LinkStatus
import {{ROOT_PACKAGE}}.connectivity.internal.ServerHealthProbe
import {{ROOT_PACKAGE}}.libcommon.lifecycle.AppForegroundWatch
import {{ROOT_PACKAGE}}.network.server.Server
import {{ROOT_PACKAGE}}.network.server.ServerProvider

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
