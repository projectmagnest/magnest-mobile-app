package io.projectmagnest.server.internal

/** Checks an Ed25519 signature. Never throws: a malformed key or signature is a wrong one. */
interface SignatureVerifier {
    fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean
}
