package io.projectmagnest.connectivity.internal

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.core.content.getSystemService
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.connectivity.ConnectivityMonitor
import io.projectmagnest.connectivity.LinkStatus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * [ConnectivityMonitor] over two callbacks: the app's **default** network (the system's choice between Wi-Fi and cellular), and
 * every **VPN**. The second one is needed because a VPN that routes only some addresses does not count as a network with internet,
 * so the default network's callback need not mention it, although it decides whether a private server is reachable.
 *
 * The callbacks bring the state themselves. Asking `activeNetwork` inside them instead would race with the system: it may still
 * name the network that was just lost.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class AndroidConnectivityMonitor internal constructor(private val context: Context) : ConnectivityMonitor {

    override val linkStatus: Flow<LinkStatus> = callbackFlow {
        val manager = checkNotNull(context.getSystemService<ConnectivityManager>()) { "no ConnectivityManager" }
        val links = Links()
        val onDefault = callback(links.defaults, links.addresses) { trySend(links.status()) }
        val onVpn = callback(links.vpns, links.addresses) { trySend(links.status()) }

        // Without any network no callback comes, so say so now. With one, its callback follows at once.
        if (manager.activeNetwork == null) trySend(LinkStatus.NONE)
        manager.registerDefaultNetworkCallback(onDefault)
        manager.registerNetworkCallback(vpnRequest(), onVpn)
        awaitClose {
            manager.unregisterNetworkCallback(onDefault)
            manager.unregisterNetworkCallback(onVpn)
        }
    }.conflate().distinctUntilChanged()

    private fun callback(
        known: MutableMap<Network, Link>,
        addresses: MutableMap<Network, List<String>>,
        changed: () -> Unit,
    ) = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            known[network] = known[network] ?: Link()
            changed()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            // "Validated" turns true when the login page of a public Wi-Fi was passed: worth another probe.
            known[network] = Link(
                isValidated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                onWifi = !networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) && (
                    networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    ),
            )
            changed()
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            addresses[network] = linkProperties.linkAddresses.mapNotNull { it.address.hostAddress }
            changed()
        }

        override fun onLost(network: Network) {
            known.remove(network)
            addresses.remove(network)
            changed()
        }
    }

    /** What the callbacks said about one network. A VPN reports the transports of the networks below it too. */
    private data class Link(val isValidated: Boolean = false, val onWifi: Boolean = false)

    /** Both callbacks run on the system's one connectivity thread, so there is no lock. */
    private class Links {
        val defaults = mutableMapOf<Network, Link>()
        val vpns = mutableMapOf<Network, Link>()
        val addresses = mutableMapOf<Network, List<String>>()

        fun status(): LinkStatus {
            // The default network can change without an `onLost` for the old one: the newest entry is the current default.
            while (defaults.size > 1) defaults.remove(defaults.keys.first())
            return if (defaults.isEmpty() && vpns.isEmpty()) {
                LinkStatus.NONE
            } else {
                LinkStatus(
                    connected = true,
                    fingerprint = "default=$defaults vpn=$vpns",
                    onWifi = defaults.values.any { it.onWifi },
                    vpnAddresses = vpns.keys.flatMapTo(mutableSetOf()) { addresses[it].orEmpty() },
                )
            }
        }
    }

    /** Built when somebody listens, not with the class: the graph creates this object in host tests too, where Android is a stub. */
    private fun vpnRequest(): NetworkRequest = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        .build()
}
