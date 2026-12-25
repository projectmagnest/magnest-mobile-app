package io.projectmagnest.auth.session

import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionEndReason

/** Why a **live** session ended, as the host tells the user. The host maps each to its text. */
enum class SessionNotice { Expired, Inactivity, SignedInElsewhere, AccessChanged, Ended }

/** What happens to the screens when a session ends on its own. The app chooses; signing out always leads to sign-in. */
enum class EndedSessionBehavior {
    /** Sign-in becomes the new root: nothing of the ended session stays visible. For shared devices and sensitive data. */
    GoToSignIn,

    /**
     * The user stays where they are with the cached content and is offered to sign in again. For an app that works offline.
     * The offer is a notice, shown once. The app must also show a permanent way to sign in while [AuthState.Unauthenticated.isEnded],
     * because after a restart, or once the notice is closed, nothing else leads there.
     */
    KeepContent,
}

/** Where the session says the user belongs. Navigation is derived from this state, never from one-shot events. */
enum class SessionDestination {
    /** The stored session is still being read, or it ended and the content stays: leave the user where they are. */
    Anywhere,

    /** No session: the sign-in screen. */
    SignIn,

    /** A live session: anywhere but the sign-in screen. */
    App,
}

/** What the host should do with its navigation right now. */
enum class SessionRoute { None, ToSignIn, LeaveSignIn }

/**
 * The host's session rules, as pure functions so every branch has a test (TEST-20).
 *
 * - **Navigation is state-driven** ([destination] + [route]): applied on every state change *and* every destination change, it is
 *   idempotent and survives a recreated activity and a restored process. A one-shot "go to sign-in" event would be lost.
 * - **A notice is raised only on a transition** ([noticeFor]): a live session that dies. A launch without a session and an explicit
 *   sign-out are silent.
 */
object SessionPolicy {

    fun destination(state: AuthState, onEnded: EndedSessionBehavior): SessionDestination = when (state) {
        AuthState.Initializing -> SessionDestination.Anywhere
        is AuthState.Authenticated -> SessionDestination.App
        is AuthState.Unauthenticated ->
            if (state.isEnded && onEnded == EndedSessionBehavior.KeepContent) SessionDestination.Anywhere else SessionDestination.SignIn
    }

    fun route(destination: SessionDestination, onSignInScreen: Boolean): SessionRoute = when {
        destination == SessionDestination.SignIn && !onSignInScreen -> SessionRoute.ToSignIn
        destination == SessionDestination.App && onSignInScreen -> SessionRoute.LeaveSignIn
        else -> SessionRoute.None
    }

    /**
     * The notice for the transition [previous] → [current], or `null` for none. The backend's precise reason wins when present,
     * even when it maps to "silent" (`LOGOUT`); the coarse reason is the fallback.
     */
    fun noticeFor(previous: AuthState?, current: AuthState): SessionNotice? {
        if (previous !is AuthState.Authenticated || current !is AuthState.Unauthenticated || !current.isEnded) return null
        // A collector can miss the states between two servers, so "live, then ended" may be about two different sessions.
        if (previous.serverId != current.serverId) return null
        val precise = current.endReason
        return if (precise != null) precise.toNotice() else current.reason.toNotice()
    }

    private fun SessionEndReason.toNotice(): SessionNotice? = when (this) {
        SessionEndReason.IDLE_TIMEOUT -> SessionNotice.Inactivity
        SessionEndReason.MAX_LIFETIME -> SessionNotice.Expired
        SessionEndReason.NEW_LOGIN -> SessionNotice.SignedInElsewhere
        SessionEndReason.ACCESS_CHANGED -> SessionNotice.AccessChanged
        SessionEndReason.LOGOUT -> null
    }

    private fun AuthState.Reason.toNotice(): SessionNotice? = when (this) {
        AuthState.Reason.SESSION_EXPIRED -> SessionNotice.Expired
        AuthState.Reason.SESSION_REVOKED -> SessionNotice.Ended
        AuthState.Reason.SIGNED_OUT, AuthState.Reason.NO_SESSION -> null
    }
}
