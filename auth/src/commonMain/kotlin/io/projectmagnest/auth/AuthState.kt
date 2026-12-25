package io.projectmagnest.auth

/**
 * The session on the **current** server, as [AuthManager.authState] publishes it. It holds no token: whoever collects or logs
 * this state must not be able to leak one.
 */
sealed interface AuthState {

    /** The stored session is being read: at launch, and for a moment after a server switch. */
    data object Initializing : AuthState

    /** A token is stored for the server with id [serverId]. Whether the server still accepts it shows with the first request.
     * [userName] is for showing only. */
    data class Authenticated(val serverId: String, val userId: String?, val userName: String? = null) : AuthState

    /**
     * No live session.
     *
     * @param serverId the server this is about; `null` while no server is chosen.
     * @param reason the coarse cause.
     * @param endReason the backend's precise cause, if it gave one the app knows; it then decides which notice is shown.
     * @param userId whose session ended, so an app that keeps showing cached content knows whose it is. `null` when nobody was
     *   signed in or the user signed out.
     */
    data class Unauthenticated(
        val serverId: String?,
        val reason: Reason,
        val endReason: SessionEndReason? = null,
        val userId: String? = null,
    ) : AuthState {
        /** The session ended on its own: it was not the user's choice, and cached content may stay visible (AUTH-13). */
        val isEnded: Boolean get() = reason == Reason.SESSION_EXPIRED || reason == Reason.SESSION_REVOKED
    }

    enum class Reason {
        /** Nothing is stored for this server, or no server is chosen. */
        NO_SESSION,

        /** Explicit [AuthManager.signOut]. */
        SIGNED_OUT,

        /** The backend no longer accepts the token: expired or unknown. */
        SESSION_EXPIRED,

        /** The backend ended the session deliberately (sign-in elsewhere, a changed access). */
        SESSION_REVOKED,
    }
}
