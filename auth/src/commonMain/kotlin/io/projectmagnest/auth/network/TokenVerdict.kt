package io.projectmagnest.auth.network

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.client.statement.HttpResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionEndReason
import io.projectmagnest.network.HttpStatus
import io.projectmagnest.network.apiError

/**
 * Decides whether a refusal means "this token is no longer valid" (AUTH-07). Backends say it differently, so this is a seam: an app
 * replaces [ExampleTokenVerdict] with its backend's rule.
 */
interface TokenVerdict {

    /** The rejection, or `null` when the answer is anything less than definitive: then the session lives on. */
    suspend fun rejection(response: HttpResponse): TokenRejection?
}

/**
 * EXAMPLE CONTRACT — adapt to your backend: a 401 whose error code is one of the known ones; `details.reason` may say why.
 *
 * The code is required on purpose. A bare 401 also comes from a proxy or a hotel Wi-Fi in front of the server, and those must not
 * sign the user out (DATA-17).
 */
@Inject
@ContributesBinding(AppScope::class)
class ExampleTokenVerdict internal constructor(private val json: Json) : TokenVerdict {

    override suspend fun rejection(response: HttpResponse): TokenRejection? {
        if (response.status.value != HttpStatus.UNAUTHORIZED) return null
        val error = response.apiError(json) ?: return null
        val reason = when (error.error) {
            "TOKEN_INVALID", "SESSION_EXPIRED" -> AuthState.Reason.SESSION_EXPIRED
            "SESSION_REVOKED" -> AuthState.Reason.SESSION_REVOKED
            else -> return null
        }
        val wireReason = ((error.details as? JsonObject)?.get("reason") as? JsonPrimitive)?.content
        return TokenRejection(reason, SessionEndReason.fromWire(wireReason))
    }
}
