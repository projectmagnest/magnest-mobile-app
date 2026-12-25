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

    @Test
    fun `sha256 gives the published digests`() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", sha256(ByteArray(0)).toHexString())
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256("abc".encodeToByteArray()).toHexString())
    }
}
