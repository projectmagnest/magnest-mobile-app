package io.projectmagnest.connectivity

/**
 * Can the app reach its server right now? Published by [NetworkStateWatch].
 *
 * - [UNKNOWN] — not determined: at start-up, right after a server switch, or while no server is selected.
 * - [ONLINE] — the health probe of the current server answered 2xx.
 * - [SERVER_UNREACHABLE] — there is a network, but the probe failed (server down, captive portal, DNS, a VPN that is off).
 * - [OFFLINE] — no network at all.
 *
 * An enum because no state carries data; promote to a sealed type only when one must.
 */
enum class NetworkState { UNKNOWN, ONLINE, SERVER_UNREACHABLE, OFFLINE }
