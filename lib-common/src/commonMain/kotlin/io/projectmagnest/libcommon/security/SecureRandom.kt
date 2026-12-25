package io.projectmagnest.libcommon.security

/** [size] bytes from the platform's cryptographic random source, for nonces and one-time secrets. `kotlin.random.Random` is not one. */
expect fun secureRandomBytes(size: Int): ByteArray
