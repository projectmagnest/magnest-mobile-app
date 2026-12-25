package io.projectmagnest.network.server

import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.io.IOException

/**
 * Where an address leads, decided by its text alone (MOB-CONN-2). A name is never looked up for it: what it leads to can change, and
 * looking it up would already tell others about it.
 */
enum class AddressKind {
    /** Only reachable in the home network: a private IP address, a name ending in `.local` or a name without a dot. */
    HOME,

    /** Reachable wherever Tailscale runs: `100.64.0.0/10`, its IPv6 range and names ending in `.ts.net`. */
    TAILSCALE,

    /** Anything else. */
    INTERNET,
    ;

    /** Whether plain HTTP may be used: at home and inside Tailscale, never over the internet. */
    val allowsHttp: Boolean get() = this != INTERNET

    companion object {

        /** @param host as in a URL; an IPv6 address with or without its brackets. */
        fun of(host: String): AddressKind {
            val name = host.lowercase().removePrefix("[").removeSuffix("]").removeSuffix(".")
            return when {
                name.isEmpty() -> INTERNET
                ':' in name -> ofIpv6(name)
                // "134744072" and "0x8.8" are IP addresses in disguise, not names without a dot.
                name.substringAfterLast('.').first().isDigit() -> ipv4(name)?.let(::ofIpv4) ?: INTERNET
                name.endsWith(".ts.net") -> TAILSCALE
                name.endsWith(".local") || '.' !in name -> HOME
                else -> INTERNET
            }
        }

        private fun ipv4(text: String): List<Int>? = text.split('.')
            // A leading zero can mean an octal number: not worth guessing.
            .map { part -> part.toIntOrNull()?.takeIf { it in 0..255 && it.toString() == part } ?: return null }
            .takeIf { it.size == 4 }

        private fun ofIpv4(ip: List<Int>): AddressKind {
            val (a, b) = ip
            return when {
                a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) -> HOME
                a == 100 && b in 64..127 -> TAILSCALE
                else -> INTERNET
            }
        }

        /** Private addresses are `fc00::/7`; Tailscale uses `fd7a:115c:a1e0::/48` of them. */
        private fun ofIpv6(ip: String): AddressKind {
            val groups = ip.substringBefore("::").split(':').map { it.toIntOrNull(radix = 16) }
            val first = groups.first() ?: return INTERNET
            return when {
                groups.take(3) == listOf(0xfd7a, 0x115c, 0xa1e0) -> TAILSCALE
                first in 0xfc00..0xfdff -> HOME
                else -> INTERNET
            }
        }
    }
}

/** A request over plain HTTP to an address that needs HTTPS. Nothing was sent. */
class HttpNotAllowedException : IOException("this address needs HTTPS")

/** The one place that enforces MOB-CONN-2; called for every hop of every request. */
internal fun requireAllowed(url: Url) {
    if (url.protocol != URLProtocol.HTTPS && !AddressKind.of(url.host).allowsHttp) throw HttpNotAllowedException()
}
