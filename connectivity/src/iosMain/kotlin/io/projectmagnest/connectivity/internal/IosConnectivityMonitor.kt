package io.projectmagnest.connectivity.internal

import platform.Network.nw_interface_type_wired
import platform.Network.nw_interface_type_wifi
import platform.Network.nw_path_uses_interface_type
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.connectivity.ConnectivityMonitor
import io.projectmagnest.connectivity.LinkStatus
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import platform.Network.nw_interface_get_name
import platform.Network.nw_path_enumerate_interfaces
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_cancel
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_unsatisfied
import platform.Network.nw_path_t
import platform.darwin.dispatch_queue_create

/**
 * [ConnectivityMonitor] over the system's path monitor (`NWPathMonitor`, through its C interface: the Swift class is not visible to
 * Kotlin). It reports the current path right after the start and every change; a VPN shows up as one more interface (`utun…`).
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@OptIn(ExperimentalForeignApi::class)
class IosConnectivityMonitor internal constructor() : ConnectivityMonitor {

    override val linkStatus: Flow<LinkStatus> = callbackFlow {
        val monitor = nw_path_monitor_create()
        nw_path_monitor_set_update_handler(monitor) { path -> trySend(path.toLinkStatus()) }
        nw_path_monitor_set_queue(monitor, dispatch_queue_create("connectivity-monitor", null))
        nw_path_monitor_start(monitor)
        awaitClose { nw_path_monitor_cancel(monitor) }
    }.conflate().distinctUntilChanged()

    private fun nw_path_t.toLinkStatus(): LinkStatus {
        val status = nw_path_get_status(this)
        // "Satisfiable" (a VPN that connects on demand) counts as connected: the probe is what makes it connect.
        if (this == null || status == nw_path_status_unsatisfied) return LinkStatus.NONE
        val interfaces = mutableListOf<String>()
        nw_path_enumerate_interfaces(this) { candidate ->
            nw_interface_get_name(candidate)?.toKString()?.let(interfaces::add)
            true
        }
        val onWifi = nw_path_uses_interface_type(this, nw_interface_type_wifi) || nw_path_uses_interface_type(this, nw_interface_type_wired)
        return LinkStatus(connected = true, fingerprint = "$status $interfaces", onWifi = onWifi)
    }
}
