package io.projectmagnest.server

import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.parseUrl
import io.projectmagnest.network.server.AddressKind
import io.projectmagnest.network.server.Server

/** One address of the server: scheme, host and port. It never breaks the rule about plain HTTP (MOB-CONN-2). */
class ServerAddress internal constructor(url: Url) {

    val isHttps: Boolean = url.protocol == URLProtocol.HTTPS

    /** Without port: what the app calls the server, which has no name of its own. */
    val host: String = url.host

    val kind: AddressKind = AddressKind.of(url.host)

    /** As people write it: `192.168.1.20:8080`. */
    val label: String = if (url.port == url.protocol.defaultPort) url.host else "${url.host}:${url.port}"

    /** Ends with `/`, as `Server.baseUrl` must. */
    val baseUrl: String = "${url.protocol.name}://$label/"

    /** This address as `:network` and the session know it. The identity key is the server's id, whatever address is used. */
    fun toServer(identityKey: String): Server = Server(baseUrl, id = identityKey)

    override fun equals(other: Any?): Boolean = other is ServerAddress && other.baseUrl == baseUrl
    override fun hashCode(): Int = baseUrl.hashCode()
    override fun toString(): String = baseUrl

    companion object {
        /** For a stored [baseUrl]; `null` when it is not one, or needs HTTPS and has none. */
        fun ofBaseUrl(baseUrl: String): ServerAddress? = parseHttpUrl(baseUrl)?.let(::ServerAddress)?.takeIf { it.isAllowed }
    }

    internal val isAllowed: Boolean get() = isHttps || kind.allowsHttp
}

/** What a person typed into the address field. */
internal sealed interface TypedAddress {

    /** Not an address at all. */
    data object Invalid : TypedAddress

    /** `http://` for an address on the internet. */
    data object NeedsHttps : TypedAddress

    /** To be tried in this order. */
    data class Candidates(val addresses: List<ServerAddress>) : TypedAddress

    companion object {

        /** Whatever follows the host is dropped: people copy the address of the page they have open. */
        fun parse(text: String): TypedAddress {
            val typed = text.trim()
            if ("://" in typed) {
                val address = parseHttpUrl(typed)?.let(::ServerAddress) ?: return Invalid
                return if (address.isAllowed) Candidates(listOf(address)) else NeedsHttps
            }
            // A bare IPv6 address has several colons, which are not a port.
            val authority = if (typed.count { it == ':' } > 1 && !typed.startsWith("[")) "[$typed]" else typed
            // HTTPS first; plain HTTP only where it may be used (MOB-CONN-1, 2).
            val addresses = listOf("https", "http").mapNotNull { scheme -> parseHttpUrl("$scheme://$authority") }
                .map(::ServerAddress)
            return if (addresses.isEmpty()) Invalid else Candidates(addresses.filter { it.isAllowed })
        }
    }
}

private fun parseHttpUrl(text: String): Url? {
    if (text.any { it.isWhitespace() || it == '\\' }) return null
    val url = parseUrl(text) ?: return null
    return url.takeIf {
        // `https://magnest.example.com@evil.example` leads to evil.example.
        (it.protocol == URLProtocol.HTTP || it.protocol == URLProtocol.HTTPS) && it.user == null && isHost(it.host) && it.port in 1..65_535
    }
}

private fun isHost(host: String): Boolean {
    if (host.startsWith("[")) {
        val ip = host.removePrefix("[").removeSuffix("]")
        return ':' in ip && ip.all { it.isLetterOrDigit() || it in ":." }
    }
    // One dot at the end is allowed: it marks a complete name.
    val labels = host.removeSuffix(".").split('.')
    return labels.none { it.isEmpty() } && host.all { it.isLetterOrDigit() || it in "-._" }
}
