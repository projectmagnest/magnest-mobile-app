package {{ROOT_PACKAGE}}.connectivity.internal

import {{ROOT_PACKAGE}}.connectivity.NetworkState

/**
 * Pure mapping (link, probe result) → [NetworkState], tested as a full truth table.
 */
internal object NetworkStateResolver {

    /** @param serverReachable the probe's answer, or `null` when there is none: not asked yet, or no server to ask. */
    fun resolve(connected: Boolean, serverReachable: Boolean?): NetworkState = when {
        !connected -> NetworkState.OFFLINE
        serverReachable == null -> NetworkState.UNKNOWN
        serverReachable -> NetworkState.ONLINE
        else -> NetworkState.SERVER_UNREACHABLE
    }
}
