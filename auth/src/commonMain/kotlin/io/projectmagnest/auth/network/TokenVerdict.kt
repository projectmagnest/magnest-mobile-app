package io.projectmagnest.auth.network

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.client.statement.HttpResponse
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.AuthState
import io.projectmagnest.network.HttpStatus
import io.projectmagnest.network.apiErrorCode

/**
 * Decides whether a refusal means "this token is no longer valid" (AUTH-07). Backends say it differently, so this is a seam: an app
 * replaces [MagnestTokenVerdict] with its backend's rule.
 */
interface TokenVerdict {

    /** The rejection, or `null` when the answer is anything less than definitive: then the session lives on. */
    suspend fun rejection(response: HttpResponse): TokenRejection?
}

/**
 * The Magnest server's rule: only a 401 with `auth.token-invalid` ends a session. The server says it for a token that was signed out,
 * expired after 90 days without use or belongs to a disabled account, and does not tell which.
 *
 * The code is required on purpose. A bare 401 also comes from a proxy or a hotel Wi-Fi in front of the server, and those must not
 * sign the user out (DATA-17). A 403 `auth.scope-missing` is about one request, not about the session.
 */
@Inject
@ContributesBinding(AppScope::class)
class MagnestTokenVerdict internal constructor(private val json: Json) : TokenVerdict {

    override suspend fun rejection(response: HttpResponse): TokenRejection? {
        if (response.status.value != HttpStatus.UNAUTHORIZED) return null
        return if (response.apiErrorCode(json) == TOKEN_INVALID) TokenRejection(AuthState.Reason.SESSION_REVOKED) else null
    }

    private companion object {
        const val TOKEN_INVALID = "auth.token-invalid"
    }
}
