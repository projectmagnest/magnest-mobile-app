package io.projectmagnest.server.internal

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import io.projectmagnest.connectivity.LinkStatus
import io.projectmagnest.server.ApiVersion
import io.projectmagnest.server.support.Host
import io.projectmagnest.server.support.InMemorySecureStore
import io.projectmagnest.server.support.MY_KEY
import io.projectmagnest.server.support.OTHER_KEY
import io.projectmagnest.server.support.ServerTestEnv
import io.projectmagnest.server.support.address
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the app offers follows the server, also when that is updated under a connected app. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultServerVersionTest {

    private val home = address("http://192.168.1.20:8080/")
    private val host = "http://192.168.1.20:8080"

    private fun TestScope.env(disk: InMemorySecureStore = InMemorySecureStore()) =
        ServerTestEnv(backgroundScope, StandardTestDispatcher(testScheduler), disk)

    private fun TestScope.settle() {
        advanceTimeBy(1)
        runCurrent()
    }

    private suspend fun TestScope.connectedTo(version: String) = env().apply {
        network.hosts += host to Host.Magnest(apiVersion = version)
        manager.connect(home, MY_KEY)
        settle()
    }

    @Test
    fun `the version is known once the server is connected`() = runTest {
        assertEquals(ApiVersion(1, 5), connectedTo("1.5.0").version.api.first())
    }

    @Test
    fun `an updated server is noticed when the app comes back to the front`() = runTest {
        val env = connectedTo("1.4.0")
        assertEquals(ApiVersion(1, 4), env.version.api.first())
        env.network.hosts[host] = Host.Magnest(apiVersion = "1.5.0")

        env.isForeground.value = false
        settle()
        env.isForeground.value = true
        settle()

        assertEquals(ApiVersion(1, 5), env.version.api.first())
    }

    @Test
    fun `an updated server is noticed at the next connection`() = runTest {
        val env = connectedTo("1.4.0")
        env.network.hosts[host] = Host.Magnest(apiVersion = "1.5.0")

        env.manager.tryAgain()
        settle()

        assertEquals(ApiVersion(1, 5), env.version.api.first())
    }

    @Test
    fun `without a connection the last version holds after a restart`() = runTest {
        val disk = connectedTo("1.5.0").disk

        val restarted = env(disk).apply { link.value = LinkStatus(connected = false, fingerprint = "") }
        advanceTimeBy(1_000)
        runCurrent()

        assertEquals(ApiVersion(1, 5), restarted.version.api.first())
    }

    @Test
    fun `the version belongs to one server`() = runTest {
        val env = connectedTo("1.5.0")
        env.network.hosts[host] = Host.Silent

        env.manager.connect(address("https://other.example/"), OTHER_KEY)
        settle()

        assertNull(env.version.api.first())
    }

    @Test
    fun `it is forgotten with the server`() = runTest {
        val env = connectedTo("1.5.0")

        env.manager.forget()
        settle()

        assertNull(env.version.api.first())
        assertNull(env.disk.entries[DefaultServerVersion.KEY])
    }

    @Test
    fun `a missing answer keeps what is known and is asked for again`() = runTest {
        val env = env()
        env.network.hosts += host to Host.Magnest(apiVersion = "from the future")
        env.manager.connect(home, MY_KEY)
        settle()
        assertNull(env.version.api.first())

        env.network.hosts[host] = Host.Silent
        env.isForeground.value = false
        settle()
        env.isForeground.value = true
        advanceTimeBy(1)
        env.network.hosts[host] = Host.Magnest(apiVersion = "1.5.0")
        advanceTimeBy(12_000)
        runCurrent()

        assertEquals(ApiVersion(1, 5), env.version.api.first())
    }
}
