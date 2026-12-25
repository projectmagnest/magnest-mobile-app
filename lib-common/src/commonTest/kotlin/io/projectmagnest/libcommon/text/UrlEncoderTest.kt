package io.projectmagnest.libcommon.text

import kotlin.test.Test
import kotlin.test.assertEquals

class UrlEncoderTest {

    @Test
    fun `unreserved characters stay readable`() {
        assertEquals("item-1_a.B~9", UrlEncoder.encode("item-1_a.B~9"))
    }

    @Test
    fun `characters with a meaning in a route are escaped`() {
        assertEquals("a%2Fb%3Fc%3D1%26d%23e%25", UrlEncoder.encode("a/b?c=1&d#e%"))
        assertEquals("%7Bid%7D", UrlEncoder.encode("{id}"))
    }

    @Test
    fun `a space is not a plus and a plus is not a space`() {
        assertEquals("a%20b%2Bc", UrlEncoder.encode("a b+c"))
    }

    @Test
    fun `text outside ASCII becomes its UTF-8 bytes`() {
        assertEquals("%C3%A9", UrlEncoder.encode("\u00e9"))
        assertEquals("%F0%9F%98%80", UrlEncoder.encode("\uD83D\uDE00"))
    }

    @Test
    fun `an empty value stays empty`() {
        assertEquals("", UrlEncoder.encode(""))
    }
}
