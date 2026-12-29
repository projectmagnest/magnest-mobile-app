package io.projectmagnest.server.internal

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import io.projectmagnest.connectivity.LinkStatus
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerNotProvenException
import io.projectmagnest.server.AddressAttempt
import io.projectmagnest.server.AddressFailure
import io.projectmagnest.server.CertificateProblem
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.support.Host
import io.projectmagnest.server.support.InMemorySecureStore
import io.projectmagnest.server.support.MY_KEY
import io.projectmagnest.server.support.OTHER_KEY
import io.projectmagnest.server.support.ServerTestEnv
import io.projectmagnest.server.support.address
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOB-CONN-5, 6 and 8: which address is used, and that nothing passes without a proof made in this network. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultServerManagerTest {

    private val home = address("http://192.168.1.20:8080/")
    private val away = address("https://nas.tail1.ts.net/")
    private val homeHost = "http://192.168.1.20:8080"
    private val awayHost = "https://nas.tail1.ts.net:443"

    private fun TestScope.env(disk: InMemorySecureStore = InMemorySecureStore()) =
        ServerTestEnv(backgroundScope, StandardTestDispatcher(testScheduler), disk)

    /** Connected at home, with the second address known. */
    private suspend fun TestScope.connectedEnv(): ServerTestEnv = env().apply {
        network.hosts += homeHost to Host.Magnest()
        network.hosts += awayHost to Host.Magnest()
        manager.connect(home, MY_KEY)
        manager.connect(away, MY_KEY)
        settle()
    }

    /** Lets a round end that has to wait for nothing but answers. */
    private fun TestScope.settle() {
        advanceTimeBy(1)
        runCurrent()
    }

    private fun ServerTestEnv.usedAddress() = (manager.connection.value as? ServerConnection.Connected)?.address

    @Test
    fun `without a stored server there is none`() = runTest {
        val env = env()
        settle()

        assertEquals(ServerConnection.NoServer, env.manager.connection.value)
        assertNull(env.manager.current.value)
    }

    @Test
    fun `the first address that proves the identity is used and all share one server id`() = runTest {
        val env = connectedEnv()
        assertEquals(home, env.usedAddress())
        assertEquals(Server(home.baseUrl, id = MY_KEY), env.manager.current.value)

        env.network.hosts -= homeHost
        env.link.value = LinkStatus(connected = true, fingerprint = "mobile")
        settle()

        assertEquals(away, env.usedAddress())
        assertEquals(Server(away.baseUrl, id = MY_KEY), env.manager.current.value)
    }

    @Test
    fun `an address that does not answer within two seconds is skipped`() = runTest {
        val env = connectedEnv()
        env.network.hosts[homeHost] = Host.Silent
        val start = currentTime
        env.manager.tryAgain()

        advanceTimeBy(1_999)
        assertEquals(ServerConnection.Checking, env.manager.connection.value)
        advanceTimeBy(10)

        assertEquals(away, env.usedAddress())
        assertEquals(2_009, currentTime - start)
    }

    @Test
    fun `another server at the address is skipped as if nobody answered`() = runTest {
        val env = connectedEnv()
        env.network.hosts[homeHost] = Host.Magnest(key = OTHER_KEY)
        env.network.hosts[awayHost] = Host.BadCertificate(CertificateProblem.EXPIRED)
        env.manager.tryAgain()
        settle()

        val expected = listOf(
            AddressAttempt(home, AddressFailure.OtherServer),
            AddressAttempt(away, AddressFailure.BadCertificate(CertificateProblem.EXPIRED)),
        )
        assertEquals(ServerConnection.Unreachable(offline = false, expected), env.manager.connection.value)
    }

    @Test
    fun `a server that repeats the right key without holding it is another server`() = runTest {
        val env = connectedEnv()
        env.network.hosts -= awayHost
        env.network.hosts[homeHost] = Host.Magnest(key = OTHER_KEY, shownKey = MY_KEY)
        env.manager.tryAgain()
        settle()

        val result = assertIs<ServerConnection.Unreachable>(env.manager.connection.value)
        assertEquals(AddressFailure.OtherServer, result.attempts.first().failure)
    }

    @Test
    fun `every change of the network drops connections and asks for a new proof`() = runTest {
        val env = connectedEnv()
        val first = env.manager.connection.value
        val drops = env.drops

        env.link.value = LinkStatus(connected = true, fingerprint = "home + vpn")
        settle()

        assertEquals(home, env.usedAddress())
        assertFalse(first === env.manager.connection.value)
        assertEquals(drops + 1, env.drops)
    }

    @Test
    fun `home addresses are skipped at once until the home network is allowed`() = runTest {
        val env = connectedEnv()
        env.network.hosts[homeHost] = Host.Silent
        env.network.hosts -= awayHost
        env.homeNetwork.isAllowed.value = false
        settle()
        val expected = listOf(AddressAttempt(home, AddressFailure.HomeNetworkNotAllowed), AddressAttempt(away, AddressFailure.NoAnswer))
        assertEquals(ServerConnection.Unreachable(offline = false, expected), env.manager.connection.value)

        env.network.hosts[homeHost] = Host.Magnest()
        env.homeNetwork.isAllowed.value = true
        settle()

        assertEquals(home, env.usedAddress())
    }

    @Test
    fun `other addresses keep working without the home network`() = runTest {
        val env = connectedEnv()

        env.homeNetwork.isAllowed.value = false
        settle()

        assertEquals(away, env.usedAddress())
    }

    @Test
    fun `without a network the app says so after a moment and recovers with the network`() = runTest {
        val env = connectedEnv()

        env.link.value = LinkStatus.NONE
        settle()
        assertEquals(ServerConnection.Checking, env.manager.connection.value)
        advanceTimeBy(500)
        runCurrent()
        assertEquals(ServerConnection.Unreachable(offline = true, emptyList()), env.manager.connection.value)

        env.link.value = LinkStatus(connected = true, fingerprint = "home again")
        settle()
        assertEquals(home, env.usedAddress())
    }

    @Test
    fun `addresses and key survive a restart and are proved again`() = runTest {
        val disk = connectedEnv().disk
        val restarted = env(disk)
        restarted.network.hosts += awayHost to Host.Magnest()
        settle()

        assertEquals(listOf(home, away), restarted.manager.addresses.value)
        assertEquals(away, restarted.usedAddress())
    }

    @Test
    fun `connecting to another server replaces the addresses and forgetting removes everything`() = runTest {
        val env = connectedEnv()

        env.manager.connect(away, OTHER_KEY)
        settle()
        assertEquals(listOf(away), env.manager.addresses.value)
        assertEquals(OTHER_KEY, env.manager.current.value?.id)

        env.manager.forget()
        settle()
        assertEquals(ServerConnection.NoServer, env.manager.connection.value)
        assertNull(env.manager.current.value)
        assertEquals(emptyMap(), env.disk.entries)
    }

    @Test
    fun `a request passes while the proof holds`() = runTest {
        val env = connectedEnv()

        assertEquals("answer", env.manager.whileProven(Server(home.baseUrl, MY_KEY)) { "answer" })
    }

    @Test
    fun `a request waits for the running check`() = runTest {
        val env = connectedEnv()
        env.network.hosts[homeHost] = Host.Silent
        env.manager.tryAgain()
        runCurrent()

        val request = async { runCatching { env.manager.whileProven(Server(away.baseUrl, MY_KEY)) { currentTime } } }
        advanceTimeBy(3_000)

        assertEquals(2_000, request.await().getOrThrow() / 1_000 * 1_000)
    }

    @Test
    fun `a request does not pass without a proof or for an address that is not the proven one`() = runTest {
        val env = connectedEnv()
        assertFailsWith<ServerNotProvenException> { env.manager.whileProven(Server(away.baseUrl, MY_KEY)) { error("sent") } }
        assertFailsWith<ServerNotProvenException> { env.manager.whileProven(Server(home.baseUrl, OTHER_KEY)) { error("sent") } }

        env.network.hosts.clear()
        env.manager.tryAgain()
        settle()

        assertFailsWith<ServerNotProvenException> { env.manager.whileProven(Server(home.baseUrl, MY_KEY)) { error("sent") } }
    }

    @Test
    fun `a running request ends when the network changes even if the same address proves itself again`() = runTest {
        val env = connectedEnv()
        val request = async { runCatching { env.manager.whileProven(Server(home.baseUrl, MY_KEY)) { awaitCancellation() } } }
        runCurrent()

        env.link.value = LinkStatus(connected = true, fingerprint = "other wifi")
        settle()

        assertIs<ServerNotProvenException>(request.await().exceptionOrNull())
        assertEquals(home, env.usedAddress())
    }

    /** MOB-CONN-8: the server restarts while the network stays the same. */
    @Test
    fun `it keeps trying with longer pauses and recovers without a tap`() = runTest {
        val env = connectedEnv()
        env.network.hosts.clear()
        env.manager.tryAgain()
        settle()
        val states = mutableListOf<ServerConnection>()
        backgroundScope.launch { env.manager.connection.collect { states += it } }
        env.network.asked.clear()

        // 3 s, 6 s, 12 s, 24 s, 48 s: five tries of both addresses in the first 93 s, then one per minute.
        advanceTimeBy(94_000)
        assertEquals(5 * 2, env.network.asked.size)
        advanceTimeBy(120_000)
        assertEquals(7 * 2, env.network.asked.size)
        assertEquals(1, states.size, "trying again is quiet")

        env.network.hosts += homeHost to Host.Magnest()
        advanceTimeBy(61_000)
        assertEquals(home, env.usedAddress())
    }

    @Test
    fun `in the background it does not try and on return it does at once`() = runTest {
        val env = connectedEnv()
        env.network.hosts.clear()
        env.manager.tryAgain()
        settle()
        env.isForeground.value = false
        env.network.asked.clear()

        advanceTimeBy(600_000)
        assertEquals(0, env.network.asked.size)

        env.network.hosts += homeHost to Host.Magnest()
        env.isForeground.value = true
        settle()
        assertEquals(home, env.usedAddress())
        assertEquals(1, env.homeNetwork.refreshes)
    }

    @Test
    fun `returning to the app asks the server without ending what runs`() = runTest {
        val env = connectedEnv()
        val before = env.manager.connection.value
        val upload = async { runCatching { env.manager.whileProven(Server(home.baseUrl, MY_KEY)) { awaitCancellation() } } }
        env.network.asked.clear()

        env.isForeground.value = false
        settle()
        env.isForeground.value = true
        settle()

        // Whether it is still there, and whether it was updated.
        assertEquals(2, env.network.asked.size)
        assertTrue(before === env.manager.connection.value)
        assertTrue(upload.isActive)
        upload.cancel()
    }

    @Test
    fun `returning to the app finds the other address when the first one is gone`() = runTest {
        val env = connectedEnv()
        env.isForeground.value = false
        env.network.hosts -= homeHost
        settle()
        env.isForeground.value = true
        settle()

        assertEquals(away, env.usedAddress())
    }

    @Test
    fun `a request without an answer ends the proof only when the server is really gone`() = runTest {
        val env = connectedEnv()
        val before = env.manager.connection.value
        val server = Server(home.baseUrl, MY_KEY)

        env.manager.onNoAnswer(server)
        settle()
        assertTrue(before === env.manager.connection.value)

        env.network.hosts -= homeHost
        env.manager.onNoAnswer(server)
        settle()
        assertEquals(away, env.usedAddress())
    }

    /** Whoever reads the session waits for this. "No server" for a moment would read as "signed out", and the kept library be deleted. */
    @Test
    fun `once loaded the stored server is there at once`() = runTest {
        val disk = connectedEnv().disk
        val restarted = env(disk)
        val seen = async(UnconfinedTestDispatcher(testScheduler)) {
            restarted.manager.awaitLoaded()
            restarted.manager.current.value?.id
        }
        settle()

        assertEquals(MY_KEY, seen.await())
    }

    /** MOB-CONN-7. */
    @Test
    fun `a Tailscale address without Tailscale says so`() = runTest {
        val env = connectedEnv()
        env.network.hosts.clear()
        fun failures() = (env.manager.connection.value as ServerConnection.Unreachable).attempts.map { it.failure }

        // A VPN of another kind does not count.
        listOf(emptySet(), setOf("10.8.0.2")).forEach { vpn ->
            env.link.value = LinkStatus(connected = true, fingerprint = "mobile", vpnAddresses = vpn)
            settle()
            assertEquals(listOf(AddressFailure.NoAnswer, AddressFailure.TailscaleOff), failures())
        }
        listOf(setOf("100.101.102.103", "fd7a:115c:a1e0::1"), null).forEach { vpn ->
            env.link.value = LinkStatus(connected = true, fingerprint = "mobile", vpnAddresses = vpn)
            settle()
            assertEquals(listOf<AddressFailure>(AddressFailure.NoAnswer, AddressFailure.NoAnswer), failures())
        }
    }

    @Test
    fun `addresses are moved and removed but the last one stays`() = runTest {
        val env = connectedEnv()

        env.manager.move(home, by = 1)
        settle()
        assertEquals(listOf(away, home), env.manager.addresses.value)
        assertEquals(away, env.usedAddress(), "the first that answers")
        env.manager.move(home, by = 5)
        env.manager.move(home, by = -5)
        assertEquals(listOf(home, away), env.manager.addresses.value)

        env.manager.remove(home)
        env.manager.remove(away)
        settle()
        assertEquals(listOf(away), env.manager.addresses.value)
        assertEquals(away, env.usedAddress())
        assertEquals(listOf(away), env(env.disk).also { settle() }.manager.addresses.value, "also after a restart")
    }

    @Test
    fun `an address of another server is not added and nothing is tried again`() = runTest {
        val env = connectedEnv()
        val drops = env.drops

        assertFalse(env.manager.add(address("https://photos.example/"), OTHER_KEY))
        assertTrue(env.manager.add(away, MY_KEY), "already there")
        settle()

        assertEquals(listOf(home, away), env.manager.addresses.value)
        assertEquals(drops, env.drops)
    }

    /** MOB-CONN-6. */
    @Test
    fun `a connection knows which addresses were skipped and why`() = runTest {
        val env = connectedEnv()
        env.network.hosts[homeHost] = Host.Magnest(key = OTHER_KEY)
        env.manager.tryAgain()
        settle()

        val connection = assertIs<ServerConnection.Connected>(env.manager.connection.value)
        assertEquals(away, connection.address)
        assertEquals(listOf(AddressAttempt(home, AddressFailure.OtherServer)), connection.skipped)
    }
}
