package io.projectmagnest.server

import io.projectmagnest.network.server.AddressKind
import io.projectmagnest.server.support.address
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** MOB-CONN-1 and 2: what a person may type, and what the app makes of it. */
class ServerAddressTest {

    private fun candidates(typed: String) =
        (TypedAddress.parse(typed) as? TypedAddress.Candidates)?.addresses?.map { it.baseUrl }

    @Test
    fun `without a scheme https comes first and http only at home`() {
        assertEquals(listOf("https://192.168.1.20:8080/", "http://192.168.1.20:8080/"), candidates("192.168.1.20:8080"))
        assertEquals(listOf("https://nas/", "http://nas/"), candidates(" nas "))
        assertEquals(listOf("https://nas.tail1.ts.net/", "http://nas.tail1.ts.net/"), candidates("nas.tail1.ts.net"))
        assertEquals(listOf("https://magnest.example.com/"), candidates("magnest.example.com"))
    }

    @Test
    fun `a typed scheme is kept and the rest of a copied page address is dropped`() {
        assertEquals(
            listOf("http://magnest.local:8080/"),
            candidates("HTTP://Magnest.local:8080/library?sort=new#top".replace("Magnest", "magnest")),
        )
        assertEquals(listOf("https://magnest.example.com/"), candidates("https://magnest.example.com:443/"))
    }

    @Test
    fun `ipv6 works with and without brackets`() {
        assertEquals(listOf("https://[fd12::1]/", "http://[fd12::1]/"), candidates("fd12::1"))
        assertEquals(listOf("http://[fd12::1]:8080/"), candidates("http://[fd12::1]:8080"))
    }

    @Test
    fun `http to the internet needs https`() {
        assertEquals(TypedAddress.NeedsHttps, TypedAddress.parse("http://magnest.example.com"))
        assertEquals(TypedAddress.NeedsHttps, TypedAddress.parse("http://8.8.8.8:8080"))
    }

    @Test
    fun `what is no address is refused`() {
        listOf(
            "", "   ", "my server", "ftp://nas", "https://", "https://nas:99999", "nas:port", "https://magnest.example.com@evil.example",
            "me@nas", "a..b", ".", "http://nas\\evil",
        ).forEach { assertEquals(TypedAddress.Invalid, TypedAddress.parse(it), it) }
    }

    @Test
    fun `an address is shown as people write it`() {
        val home = address("http://192.168.1.20:8080/")

        assertEquals("192.168.1.20:8080", home.label)
        assertEquals("192.168.1.20", home.host)
        assertEquals(AddressKind.HOME, home.kind)
        assertEquals("magnest.example.com", address("https://magnest.example.com/").label)
    }

    @Test
    fun `a stored address that breaks the rule is not used`() {
        assertNull(ServerAddress.ofBaseUrl("http://magnest.example.com/"))
        assertNull(ServerAddress.ofBaseUrl("nonsense"))
    }
}
