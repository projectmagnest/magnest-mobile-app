package io.projectmagnest.connect.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-CONN-10: signing out must not look done while the token still works. */
class ServerSessionRevokerTest {

    @Test
    fun `only a success and an already ended token count`() {
        assertEquals(listOf(204, 401), listOf(204, 401, 403, 404, 406, 429, 500, 503).filter(::tokenHasEnded))
    }
}
