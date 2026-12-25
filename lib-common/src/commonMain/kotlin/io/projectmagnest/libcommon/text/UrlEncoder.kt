package io.projectmagnest.libcommon.text

/**
 * Percent-encodes a value for a URL path segment or a query value: a navigation route (`XRoutes.details(id)`) or a
 * request path built by hand.
 *
 * Letters, digits and `-` `.` `_` `~` stay as they are (the "unreserved" set of RFC 3986); every other character becomes
 * the `%XX` form of its UTF-8 bytes. A space is `%20`, never `+`, which only form bodies decode.
 *
 * Here instead of the platforms' own encoders (`android.net.Uri`, `NSString`), because they disagree on which
 * characters they keep, and a route must be the same text on both platforms.
 */
object UrlEncoder {

    private const val HEX = "0123456789ABCDEF"

    fun encode(value: String): String = buildString(value.length) {
        value.encodeToByteArray().forEach { byte ->
            val code = byte.toInt() and 0xFF
            if (isUnreserved(code)) {
                append(code.toChar())
            } else {
                append('%').append(HEX[code shr 4]).append(HEX[code and 0xF])
            }
        }
    }

    private fun isUnreserved(code: Int): Boolean = when (code.toChar()) {
        in 'a'..'z', in 'A'..'Z', in '0'..'9', '-', '.', '_', '~' -> true
        else -> false
    }
}
