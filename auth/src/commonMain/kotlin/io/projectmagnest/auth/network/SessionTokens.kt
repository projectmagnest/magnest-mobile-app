package io.projectmagnest.auth.network

import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionEndReason
import io.projectmagnest.network.server.Server

/** The session as the HTTP stack sees it. For this module's own network code; features and the host use `AuthManager`. */
interface SessionTokens {

    /** The token for [server], or `null`. Waits only while the stored session of the current server is still being read. */
    suspend fun tokenFor(server: Server): String?

    /**
     * The backend refused [token] for good. Ends the session **only if** [token] is still the live one of [server]: a late answer
     * for an old token must not end a newer session (AUTH-06).
     */
    suspend fun onTokenRejected(server: Server, token: String, rejection: TokenRejection)
}

/** A definitive "this token is no longer valid". */
data class TokenRejection(val reason: AuthState.Reason, val endReason: SessionEndReason? = null)
