package io.projectmagnest.auth.network

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.request
import io.ktor.http.HttpHeaders
import io.projectmagnest.network.ApiObserver
import io.projectmagnest.network.ServerHeader
import io.projectmagnest.network.server.Server

private const val BEARER = "Bearer "

/** Attaches the session's token to the current server's requests. A backend that wants a cookie changes [name] and [value]. */
@Inject
@ContributesIntoSet(AppScope::class)
class BearerHeader internal constructor(private val tokens: SessionTokens) : ServerHeader {

    override val name: String = HttpHeaders.Authorization

    override suspend fun value(server: Server): String? = tokens.tokenFor(server)?.let { BEARER + it }
}

/** Notices a refused token. It reads the token the request really carried, because by now another one may be live. */
@Inject
@ContributesIntoSet(AppScope::class)
class RejectedTokenObserver internal constructor(
    private val tokens: SessionTokens,
    private val verdict: TokenVerdict,
) : ApiObserver {

    override suspend fun onErrorResponse(server: Server, response: HttpResponse) {
        val sent = response.request.headers[HttpHeaders.Authorization]?.takeIf { it.startsWith(BEARER) } ?: return
        val rejection = verdict.rejection(response) ?: return
        tokens.onTokenRejected(server, sent.removePrefix(BEARER), rejection)
    }
}
