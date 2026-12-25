package io.projectmagnest.connectivity.internal

import kotlinx.coroutines.flow.Flow

/** What the platform says about the network. Implemented once per platform; everything above it is common and tested. */
interface ConnectivityMonitor {

    /** Emits the current link first, then every change. An equal link is not a change. */
    val linkStatus: Flow<LinkStatus>
}

/**
 * @param connected there is a network. Deliberately not "with internet": a server at home, or behind a VPN that routes only some
 *   addresses, is reachable without it. Whether the server answers is the probe's question.
 * @param fingerprint identifies *which* networks these are. It changes when the phone moves to another network or a VPN turns on
 *   or off, so that also a change from "connected" to "connected" starts a new probe.
 */
data class LinkStatus(val connected: Boolean, val fingerprint: String = "") {
    companion object {
        val NONE = LinkStatus(connected = false)
    }
}
