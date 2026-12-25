package io.projectmagnest.server.internal

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.network.server.AddressKind
import io.projectmagnest.server.HomeNetworkAccess
import io.projectmagnest.server.ServerAddress

/** Finds the IP addresses of a name. */
interface NameLookup {
    /** As text; empty when the name is unknown or nobody answers. Never throws. */
    suspend fun ipsOf(host: String): List<String>
}

/** Knows which addresses the phone would block, so that nobody waits for their time-out. */
@Inject
class HomeNetworkGuard internal constructor(private val access: HomeNetworkAccess, private val names: NameLookup) {

    internal val isAllowed: StateFlow<Boolean> get() = access.isAllowed

    /** The user may have been in the settings. */
    internal fun refresh() = access.refresh()

    internal suspend fun blocks(address: ServerAddress): Boolean {
        if (access.isAllowed.value) return false
        return when (address.kind) {
            AddressKind.HOME -> true
            AddressKind.TAILSCALE -> false
            // At home, a public name can lead straight to the server's private IP address. With another one beside it, trying is worth it.
            AddressKind.INTERNET -> !address.isIp && names.ipsOf(address.host).let { ips ->
                ips.isNotEmpty() && ips.all { AddressKind.of(it) == AddressKind.HOME }
            }
        }
    }

    private val ServerAddress.isIp: Boolean get() = host.startsWith("[") || host.substringAfterLast('.').firstOrNull()?.isDigit() == true
}
