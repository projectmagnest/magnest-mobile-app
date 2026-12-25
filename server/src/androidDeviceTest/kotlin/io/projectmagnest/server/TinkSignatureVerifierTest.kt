package io.projectmagnest.server

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith
import io.projectmagnest.server.internal.TinkSignatureVerifier
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** On a device, because the point is the oldest supported Android. The vector is test 2 of RFC 8032, section 7.1. */
@RunWith(AndroidJUnit4::class)
class TinkSignatureVerifierTest {

    private val key = "3d4017c3e843895a92b70aa74d1b7ebc9c982ccf2ec4968cc0cd55f12af4660c".hexToByteArray()
    private val message = "72".hexToByteArray()
    private val signature = (
        "92a009a9f0d4cab8720e820b5f642540a2b27b5416503f8fb3762223ebdb69da" +
            "085ac1e43e15996e458f3613d0f11d8c387b2eaeb4302aeeb00d291612bb0c00"
        ).hexToByteArray()

    @Test
    fun aRightSignatureIsAcceptedAndAnythingElseIsNot() {
        val verifier = TinkSignatureVerifier()

        assertTrue(verifier.verify(key, message, signature))
        assertFalse(verifier.verify(key, "73".hexToByteArray(), signature))
        assertFalse(verifier.verify(key, message, signature.copyOf().also { it[0] = 0 }))
        assertFalse(verifier.verify(key.reversedArray(), message, signature))
        assertFalse(verifier.verify(ByteArray(3), message, signature))
        assertFalse(verifier.verify(key, message, ByteArray(0)))
    }
}
