package io.projectmagnest.auth.session

import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.AuthState.Reason
import io.projectmagnest.auth.SessionEndReason
import io.projectmagnest.auth.session.EndedSessionBehavior.GoToSignIn
import io.projectmagnest.auth.session.EndedSessionBehavior.KeepContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SessionPolicyTest {

    private val live = AuthState.Authenticated("home", "alice")
    private fun ended(reason: Reason, precise: SessionEndReason? = null) = AuthState.Unauthenticated("home", reason, precise)

    @Test
    fun `destination follows the session`() {
        EndedSessionBehavior.entries.forEach { onEnded ->
            assertEquals(SessionDestination.Anywhere, SessionPolicy.destination(AuthState.Initializing, onEnded))
            assertEquals(SessionDestination.App, SessionPolicy.destination(live, onEnded))
            assertEquals(SessionDestination.SignIn, SessionPolicy.destination(ended(Reason.NO_SESSION), onEnded))
            assertEquals(SessionDestination.SignIn, SessionPolicy.destination(ended(Reason.SIGNED_OUT), onEnded))
        }
    }

    @Test
    fun `only the app's choice decides whether an ended session leaves the content`() {
        listOf(Reason.SESSION_EXPIRED, Reason.SESSION_REVOKED).forEach { reason ->
            assertEquals(SessionDestination.SignIn, SessionPolicy.destination(ended(reason), GoToSignIn))
            assertEquals(SessionDestination.Anywhere, SessionPolicy.destination(ended(reason), KeepContent))
        }
    }

    @Test
    fun `route moves only on a mismatch between destination and screen`() {
        assertEquals(SessionRoute.ToSignIn, SessionPolicy.route(SessionDestination.SignIn, onSignInScreen = false))
        assertEquals(SessionRoute.None, SessionPolicy.route(SessionDestination.SignIn, onSignInScreen = true))
        assertEquals(SessionRoute.LeaveSignIn, SessionPolicy.route(SessionDestination.App, onSignInScreen = true))
        assertEquals(SessionRoute.None, SessionPolicy.route(SessionDestination.App, onSignInScreen = false))
        assertEquals(SessionRoute.None, SessionPolicy.route(SessionDestination.Anywhere, onSignInScreen = false))
        assertEquals(SessionRoute.None, SessionPolicy.route(SessionDestination.Anywhere, onSignInScreen = true))
    }

    @Test
    fun `only a live session that dies raises a notice`() {
        assertNull(SessionPolicy.noticeFor(AuthState.Initializing, ended(Reason.SESSION_EXPIRED)), "ended before this launch")
        assertNull(SessionPolicy.noticeFor(null, ended(Reason.SESSION_EXPIRED)), "first emission")
        assertNull(SessionPolicy.noticeFor(live.copy(serverId = "work"), ended(Reason.SESSION_EXPIRED)), "another server")
        assertNull(SessionPolicy.noticeFor(live, ended(Reason.SIGNED_OUT)), "explicit sign-out is silent")
        assertEquals(SessionNotice.Expired, SessionPolicy.noticeFor(live, ended(Reason.SESSION_EXPIRED)))
        assertEquals(SessionNotice.Ended, SessionPolicy.noticeFor(live, ended(Reason.SESSION_REVOKED)))
    }

    @Test
    fun `the precise backend reason wins over the coarse one`() {
        val expected = mapOf(
            SessionEndReason.IDLE_TIMEOUT to SessionNotice.Inactivity,
            SessionEndReason.MAX_LIFETIME to SessionNotice.Expired,
            SessionEndReason.NEW_LOGIN to SessionNotice.SignedInElsewhere,
            SessionEndReason.ACCESS_CHANGED to SessionNotice.AccessChanged,
            SessionEndReason.LOGOUT to null,
        )
        SessionEndReason.entries.forEach { reason ->
            assertEquals(expected.getValue(reason), SessionPolicy.noticeFor(live, ended(Reason.SESSION_REVOKED, reason)), reason.name)
        }
    }

    @Test
    fun `wire reasons map by lower-case name and unknown ones to null`() {
        assertEquals(SessionEndReason.NEW_LOGIN, SessionEndReason.fromWire("new_login"))
        assertNull(SessionEndReason.fromWire("NEW_LOGIN"))
        assertNull(SessionEndReason.fromWire("from_the_future"))
        assertNull(SessionEndReason.fromWire(null))
    }
}
