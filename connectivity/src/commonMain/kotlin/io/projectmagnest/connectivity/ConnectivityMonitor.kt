package io.projectmagnest.connectivity

import kotlinx.coroutines.flow.Flow

/** What the platform says about the network. Implemented once per platform; everything above it is common and tested. */
interface ConnectivityMonitor {

    /** Emits the current link first, then every change. An equal link is not a change. */
    val linkStatus: Flow<LinkStatus>
}

/**
 * @param connected there is a network. Deliberately not "with internet": a server at home, or behind a VPN that routes only some
 *   addresses, is reachable without it. Whether the server answers is for `:server` to find out.
 * @param fingerprint identifies *which* networks these are. It changes when the phone moves to another network or a VPN turns on
 *   or off, so that also a change from "connected" to "connected" is seen.
 * @param onWifi traffic goes over Wi-Fi or a cable, also below a VPN, and not over mobile data. A hotspot of another phone is Wi-Fi.
 * @param vpnAddresses the phone's own IP addresses inside its VPNs, which tell one VPN from another; `null` where the platform does not say.
 */
data class LinkStatus(
    val connected: Boolean,
    val fingerprint: String = "",
    val onWifi: Boolean = false,
    val vpnAddresses: Set<String>? = null,
) {
    companion object {
        val NONE = LinkStatus(connected = false)
    }
}
