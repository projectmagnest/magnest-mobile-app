package io.projectmagnest.server.internal

import com.google.crypto.tink.subtle.Ed25519Verify
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import java.security.GeneralSecurityException

/** Through Tink, because Android knows Ed25519 only since version 13. */
@Inject
@ContributesBinding(AppScope::class)
class TinkSignatureVerifier internal constructor() : SignatureVerifier {

    override fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean = try {
        Ed25519Verify(publicKey).verify(signature, message)
        true
    } catch (_: GeneralSecurityException) {
        false
    } catch (_: IllegalArgumentException) {
        false // a key of the wrong length
    }
}
