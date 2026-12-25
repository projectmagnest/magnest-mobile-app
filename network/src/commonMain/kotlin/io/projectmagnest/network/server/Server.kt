package io.projectmagnest.network.server

import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.parseUrl

/**
 * The backend the app talks to right now.
 *
 * @param baseUrl scheme, host, optional port and base path, ending with `/`: paths are appended to it.
 * @param id identifies the server in stored data (tokens, caches). It defaults to [baseUrl]; an app that reaches one server
 *   under several addresses gives them the same id, so moving between the addresses is not a server switch.
 */
data class Server(val baseUrl: String, val id: String = baseUrl) {

    private val origin: Url = requireNotNull(parseBaseUrl(baseUrl)) {
        "Server.baseUrl must be an http(s) URL ending with '/' (was '$baseUrl')"
    }

    /** Whether [url] has this server's origin: scheme, host and port. Only such a request may carry its credentials. */
    fun isOriginOf(url: Url): Boolean =
        url.protocol == origin.protocol && url.host.equals(origin.host, ignoreCase = true) && url.port == origin.port

    companion object {

        /** For an address a person typed: check it before creating a [Server], which throws on a bad one. */
        fun isValidBaseUrl(url: String): Boolean = parseBaseUrl(url) != null

        private fun parseBaseUrl(url: String): Url? = url
            .takeIf { it.endsWith("/") && "://" in it && it.none(Char::isWhitespace) }
            ?.let(::parseUrl)
            ?.takeIf { (it.protocol == URLProtocol.HTTP || it.protocol == URLProtocol.HTTPS) && it.host.isNotEmpty() }
    }
}
