package io.projectmagnest.libcommon.security

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.refTo
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH

@OptIn(ExperimentalForeignApi::class)
actual fun sha256(data: ByteArray): ByteArray = UByteArray(CC_SHA256_DIGEST_LENGTH).also { digest ->
    // The address of element 0 does not exist in an empty array.
    if (data.isEmpty()) {
        CC_SHA256(null, 0u, digest.refTo(0))
    } else {
        data.usePinned { CC_SHA256(it.addressOf(0), data.size.convert(), digest.refTo(0)) }
    }
}.asByteArray()
