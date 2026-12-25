package io.projectmagnest.libcommon.security

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.posix.arc4random_buf

@OptIn(ExperimentalForeignApi::class)
actual fun secureRandomBytes(size: Int): ByteArray = ByteArray(size).also { bytes ->
    // The address of element 0 does not exist in an empty array.
    if (size > 0) bytes.usePinned { arc4random_buf(it.addressOf(0), size.convert()) }
}
