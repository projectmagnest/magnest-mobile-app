package io.projectmagnest.server.internal

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import io.projectmagnest.server.CertificateProblem
import io.projectmagnest.server.ServerCheck
import io.projectmagnest.server.support.FakeHomeNetwork
import io.projectmagnest.server.support.FakeNetwork
import io.projectmagnest.server.support.Host
import io.projectmagnest.server.support.MY_KEY
import io.projectmagnest.server.support.OTHER_KEY
import io.projectmagnest.server.support.address
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** MOB-CONN-1, 2 and 3: every answer the connect screen can give before a sign-in page opens. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultServerCheckerTest {

    private val homeNetwork = FakeHomeNetwork()

    private suspend fun TestScope.check(typed: String, vararg hosts: Pair<String, Host>): Pair<ServerCheck, List<String>> {
        val network = FakeNetwork(StandardTestDispatcher(testScheduler)).apply { this.hosts += hosts }
        return DefaultServerChecker(network.probe, homeNetwork.guard).check(typed) to network.asked
    }

    @Test
    fun `without a scheme https is preferred`() = runTest {
        val (result, _) = check("nas:8080", "https://nas:8080" to Host.Magnest(), "http://nas:8080" to Host.Magnest())

        assertEquals(ServerCheck.Ready(address("https://nas:8080/"), MY_KEY), result)
    }

    @Test
    fun `a home server without https is found over http`() = runTest {
        val magnest = "http://192.168.1.20:8080" to Host.Magnest()

        assertEquals(ServerCheck.Ready(address("http://192.168.1.20:8080/"), MY_KEY), check("192.168.1.20:8080", magnest).first)
        assertEquals(
            ServerCheck.Ready(address("http://192.168.1.20:8080/"), MY_KEY),
            check("192.168.1.20:8080", magnest, "https://192.168.1.20:8080" to Host.Page()).first,
        )
    }

    @Test
    fun `a port that swallows requests does not keep the user waiting`() = runTest {
        val (result, _) = check("192.168.1.20", "https://192.168.1.20:443" to Host.Silent, "http://192.168.1.20:80" to Host.Magnest())

        assertEquals(ServerCheck.Ready(address("http://192.168.1.20/"), MY_KEY), result)
        assertEquals(DefaultServerChecker.TIMEOUT_MILLIS, currentTime)
    }

    @Test
    fun `an internet address is never asked over http`() = runTest {
        val (typedHttp, askedHttp) = check("http://magnest.example.com", "http://magnest.example.com:80" to Host.Magnest())
        val (bare, askedBare) = check("magnest.example.com", "http://magnest.example.com:80" to Host.Magnest())

        assertEquals(ServerCheck.NeedsHttps to emptyList(), typedHttp to askedHttp)
        assertEquals(ServerCheck.NoAnswer to listOf("https://magnest.example.com:443"), bare to askedBare)
    }

    @Test
    fun `nothing answers and something else answers are told apart`() = runTest {
        assertEquals(ServerCheck.NoAnswer, check("nas").first)
        assertEquals(ServerCheck.NoAnswer, check("nas", "http://nas:80" to Host.Page(status = 502)).first)
        assertEquals(ServerCheck.NotMagnest, check("nas", "http://nas:80" to Host.Page()).first)
        assertEquals(ServerCheck.NotMagnest, check("nas", "http://nas:80" to Host.Page(status = 404)).first)
        assertEquals(ServerCheck.InvalidAddress, check("my nas").first)
    }

    @Test
    fun `a refused certificate stops and never falls back to http`() = runTest {
        CertificateProblem.entries.forEach { problem ->
            val (result, asked) = check("nas", "https://nas:443" to Host.BadCertificate(problem), "http://nas:80" to Host.Magnest())

            assertEquals(ServerCheck.BadCertificate(problem), result)
            assertEquals(listOf("https://nas:443"), asked)
        }
    }

    @Test
    fun `a server that is not ready for sign-in says why`() = runTest {
        suspend fun answer(server: Host.Magnest) = check("http://nas", "http://nas:80" to server).first

        assertEquals(ServerCheck.SetupNotFinished, answer(Host.Magnest(setupOpen = true)))
        assertEquals(ServerCheck.UseHttpsAddress, answer(Host.Magnest(httpsRequired = true)))
        assertEquals(ServerCheck.TooOld, answer(Host.Magnest(apiVersion = "1.3.9")))
        assertEquals(ServerCheck.TooOld, answer(Host.Magnest(apiVersion = "1.0.0", shownKey = null)))
    }

    @Test
    fun `a server that shows a key it does not hold is not trusted`() = runTest {
        val (result, _) = check("http://nas", "http://nas:80" to Host.Magnest(key = OTHER_KEY, shownKey = MY_KEY))

        assertEquals(ServerCheck.NotMagnest, result)
    }

    @Test
    fun `a proof can be asked for again before a secret is sent`() = runTest {
        val network = FakeNetwork(StandardTestDispatcher(testScheduler)).apply { hosts["http://nas:80"] = Host.Magnest() }
        val checker = DefaultServerChecker(network.probe, homeNetwork.guard)

        assertTrue(checker.proves(address("http://nas/"), MY_KEY))
        assertFalse(checker.proves(address("http://nas/"), OTHER_KEY))
        network.hosts.clear()
        assertFalse(checker.proves(address("http://nas/"), MY_KEY))
    }

    @Test
    fun `a home address is not even tried before the home network is allowed`() = runTest {
        val magnest = "http://192.168.1.20:8080" to Host.Magnest()
        homeNetwork.isAllowed.value = false
        val (refused, asked) = check("192.168.1.20:8080", magnest)
        homeNetwork.isAllowed.value = true
        val (allowed, _) = check("192.168.1.20:8080", magnest)

        assertEquals("192.168.1.20:8080", assertIs<ServerCheck.HomeNetworkNotAllowed>(refused).address.label)
        assertEquals(emptyList(), asked)
        assertIs<ServerCheck.Ready>(allowed)
    }

    @Test
    fun `versions are compared as numbers`() {
        listOf("1.4.0", "1.10.0", "2.0.0", "1.4.0-rc.1").forEach { assertTrue(DefaultServerChecker.knowsThisApp(it), it) }
        listOf("1.3.0", "0.9.0", "", "x.y", "1").forEach { assertFalse(DefaultServerChecker.knowsThisApp(it), it) }
    }
}
