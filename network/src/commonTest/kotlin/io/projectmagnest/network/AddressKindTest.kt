package io.projectmagnest.network

import io.projectmagnest.network.server.AddressKind
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-CONN-2: which addresses count as home, Tailscale and internet. */
class AddressKindTest {

    private fun assertKind(kind: AddressKind, vararg hosts: String) = hosts.forEach { assertEquals(kind, AddressKind.of(it), it) }

    @Test
    fun `private addresses and local names are at home`() = assertKind(
        AddressKind.HOME,
        "10.0.0.1", "10.255.255.255", "172.16.0.1", "172.31.255.255", "192.168.1.20", "nas", "NAS", "nas.",
        "magnest.local", "Magnest.LOCAL",
        "fc00::1", "[fd12:3456::1]", "fdff::",
    )

    @Test
    fun `the Tailscale ranges and names are Tailscale`() = assertKind(
        AddressKind.TAILSCALE,
        "100.64.0.1",
        "100.127.255.255",
        "nas.tail1234.ts.net",
        "fd7a:115c:a1e0::1",
        "[fd7a:115c:a1e0:ab12::1]",
    )

    @Test
    fun `everything beside the ranges is the internet`() = assertKind(
        AddressKind.INTERNET,
        "11.0.0.1", "172.15.0.1", "172.32.0.1", "192.169.0.1", "100.63.255.255", "100.128.0.1", "8.8.8.8", "169.254.1.1", "127.0.0.1",
        "magnest.example.com", "local.example.com", "ts.net.example.com", "evil-ts.net", "notlocal.com",
        "2001:db8::1", "[::1]", "fe80::1", "fbff::1", "fe00::1", "::ffff:192.168.1.1", "",
    )

    @Test
    fun `an ip address in disguise is not a name without a dot`() = assertKind(
        AddressKind.INTERNET,
        "134744072",
        "0x08080808",
        "010.8.8.8",
        "192.168.1",
        "192.168.1.256",
        "8.8.2056",
    )
}
