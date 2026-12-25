package io.projectmagnest.auth

/**
 * Whose data something on the phone is: a user on a server, never an address. [userId] is empty when the server names no user.
 */
data class SessionOwner(val serverId: String, val userId: String)

/**
 * The user the app works for. A session that ended on its own still has its owner, so what they saved is kept until they sign in again;
 * after a sign-out there is none.
 */
val AuthState.owner: SessionOwner?
    get() = when (this) {
        AuthState.Initializing -> null
        is AuthState.Authenticated -> SessionOwner(serverId, userId.orEmpty())
        is AuthState.Unauthenticated -> serverId?.takeIf { isEnded }?.let { SessionOwner(it, userId.orEmpty()) }
    }
