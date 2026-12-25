package io.projectmagnest.auth.store

import kotlin.test.Test
import kotlin.test.assertFalse

class StoredSessionTest {

    @Test
    fun `the token never reaches a log line`() {
        assertFalse("secret-token" in StoredSession(token = "secret-token").toString())
    }
}
