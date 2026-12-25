package io.projectmagnest.libcommon.security

/** The SHA-256 digest of [data], 32 bytes. */
expect fun sha256(data: ByteArray): ByteArray
