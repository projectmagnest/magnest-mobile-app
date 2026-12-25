package io.projectmagnest.server.internal

import kotlinx.coroutines.test.runTest
import io.projectmagnest.server.support.FakeHomeNetwork
import io.projectmagnest.server.support.address
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** MOB-CONN-4: which addresses need the user's permission for the home network. */
class HomeNetworkGuardTest {

    private val phone = FakeHomeNetwork(allowed = false)

    private suspend fun blocks(baseUrl: String) = phone.guard.blocks(address(baseUrl))

    @Test
    fun `home addresses need it and Tailscale does not`() = runTest {
        listOf("http://192.168.1.20:8080/", "http://nas/", "https://magnest.local/", "http://[fd12::1]/").forEach {
            assertTrue(blocks(it), it)
        }
        listOf("http://100.64.0.1/", "https://nas.tail1.ts.net/", "https://8.8.8.8/", "https://[2001:db8::1]/").forEach {
            assertFalse(blocks(it), it)
        }
        assertEquals(emptyList(), phone.lookedUp)
    }

    @Test
    fun `a public name needs it when it leads only into the home network`() = runTest {
        phone.ips["home.example.com"] = listOf("192.168.1.20", "fd12:0:0:0:0:0:0:1")
        phone.ips["both.example.com"] = listOf("192.168.1.20", "203.0.113.7")
        phone.ips["public.example.com"] = listOf("203.0.113.7")

        assertTrue(blocks("https://home.example.com/"))
        assertFalse(blocks("https://both.example.com/"))
        assertFalse(blocks("https://public.example.com/"))
        assertFalse(blocks("https://unknown.example.com/"))
    }

    @Test
    fun `nothing is blocked or looked up once it is allowed`() = runTest {
        phone.isAllowed.value = true

        assertFalse(blocks("http://nas/"))
        assertFalse(blocks("https://home.example.com/"))
        assertEquals(emptyList(), phone.lookedUp)
    }
}
