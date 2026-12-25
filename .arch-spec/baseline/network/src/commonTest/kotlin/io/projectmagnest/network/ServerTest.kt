package io.projectmagnest.network

import io.ktor.http.Url
import io.projectmagnest.network.server.Server
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerTest {

    @Test
    fun `an address without a trailing slash is refused when the server is created`() {
        assertFailsWith<IllegalArgumentException> { Server("https://api.example.test/v2") }
    }

    @Test
    fun `typed text can be checked before a server is created`() {
        listOf("", "api.example.test/", "ftp://api.example.test/", "https:///", "https://api example.test/").forEach {
            assertFalse(Server.isValidBaseUrl(it), it)
        }
        listOf("https://api.example.test/", "http://192.168.1.20:8080/base/").forEach { assertTrue(Server.isValidBaseUrl(it), it) }
    }

    @Test
    fun `the id defaults to the address`() {
        assertEquals("https://api.example.test/", Server("https://api.example.test/").id)
    }

    @Test
    fun `only the same scheme and host and port are the same origin`() {
        val server = Server("https://api.example.test/base/")

        assertTrue(server.isOriginOf(Url("https://API.example.test:443/other")))
        assertFalse(server.isOriginOf(Url("http://api.example.test/base/")))
        assertFalse(server.isOriginOf(Url("https://api.example.test:8443/base/")))
        assertFalse(server.isOriginOf(Url("https://example.test/base/")))
        assertFalse(server.isOriginOf(Url("https://api.example.test.evil.test/base/")))
        assertFalse(server.isOriginOf(Url("https://api.example.test@evil.test/base/")))
    }
}
