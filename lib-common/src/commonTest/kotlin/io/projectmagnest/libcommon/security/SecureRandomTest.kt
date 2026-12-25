package io.projectmagnest.libcommon.security

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SecureRandomTest {

    @Test
    fun `every call returns other bytes of the asked size`() {
        assertEquals(32, secureRandomBytes(32).size)
        assertEquals(0, secureRandomBytes(0).size)
        assertFalse(secureRandomBytes(32).contentEquals(secureRandomBytes(32)))
    }
}
