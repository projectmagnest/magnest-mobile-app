package io.projectmagnest.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SessionOwnerTest {

    @Test
    fun `a session that ended by itself keeps its owner`() {
        val alex = SessionOwner("s", "alex")

        assertEquals(alex, AuthState.Authenticated("s", "alex").owner)
        assertEquals(alex, AuthState.Unauthenticated("s", AuthState.Reason.SESSION_REVOKED, userId = "alex").owner)
        assertEquals(alex, AuthState.Unauthenticated("s", AuthState.Reason.SESSION_EXPIRED, userId = "alex").owner)
    }

    @Test
    fun `after a sign-out or without a server there is no owner`() {
        assertNull(AuthState.Unauthenticated("s", AuthState.Reason.SIGNED_OUT).owner)
        assertNull(AuthState.Unauthenticated("s", AuthState.Reason.NO_SESSION).owner)
        assertNull(AuthState.Unauthenticated(null, AuthState.Reason.NO_SESSION).owner)
        assertNull(AuthState.Initializing.owner)
    }
}
