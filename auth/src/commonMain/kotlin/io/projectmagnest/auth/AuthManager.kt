package io.projectmagnest.auth

import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.network.server.Server

/**
 * The single source of truth for the session and the only way into it.
 *
 * How a token is **obtained** is not decided here: the app has its own sign-in (a form, the browser, a pairing code) and hands
 * the result to [signIn]. Every suspend function is main-safe and none throws for an expected failure.
 */
interface AuthManager {

    /** Hot, always has a value. Follows the current server: after a switch it is that server's session. */
    val authState: StateFlow<AuthState>

    /**
     * The sign-in seam: stores [token] for [server] and, if that is the current server, publishes [AuthState.Authenticated].
     *
     * An app that adds a server signs in **before** it makes the server current: the switch then finds the token and no
     * signed-out state is shown in between.
     *
     * @param token a credential: never log or keep it.
     * @param userId identifies the user in caches and in [AuthState]; `null` if the backend gives none.
     */
    suspend fun signIn(server: Server, token: String, userId: String? = null, userName: String? = null)

    /**
     * Signs out of the current server: asks the contributed [SessionRevoker] to revoke the token, for a few seconds at most, then
     * **always** wipes it here. Idempotent.
     */
    suspend fun signOut()

    /** Wipes the stored session of a server the app no longer knows. The current server's session ends as signed out. */
    suspend fun forget(serverId: String)
}

/**
 * Tells the backend that the current token is no longer used. The app contributes one, usually a small service over `ApiClient`.
 * Without it sign-out is local only.
 */
fun interface SessionRevoker {

    /**
     * Returns `true` when the token no longer works: the backend ended it, or it had ended before. `false` asks for a retry. A refusal
     * is not a success: the token would stay valid without anybody noticing.
     */
    suspend fun revoke(): Boolean
}
