package io.projectmagnest.server.internal

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import io.projectmagnest.server.AddressAttempt
import io.projectmagnest.server.AddressFailure
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.server.TailscaleHelp
import io.projectmagnest.server.support.address
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-CONN-7: from "turn it on" to connected, or to "it needs you". */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultTailscaleTest {

    private val away = address("https://nas.tail1.ts.net/")
    private val isForeground = MutableStateFlow(true)
    private val servers = FakeServers()
    private val calls = mutableListOf<String>()

    private val app = object : TailscaleApp {
        override fun isInstalled() = true
        override fun turnOn() {
            calls += "turn on"
        }
        override fun open() {
            calls += "open"
        }
        override fun get() {
            calls += "get"
        }
    }

    private fun lost(failure: AddressFailure) = ServerConnection.Unreachable(offline = false, listOf(AddressAttempt(away, failure)))

    private fun TestScope.tailscale(): DefaultTailscale {
        servers.connection.value = lost(AddressFailure.TailscaleOff)
        val foreground = object : AppForegroundWatch {
            override val isForeground = this@DefaultTailscaleTest.isForeground
        }
        return DefaultTailscale(app, servers, foreground, backgroundScope)
    }

    private fun TestScope.visitTailscale() {
        isForeground.value = false
        runCurrent()
        isForeground.value = true
        runCurrent()
    }

    @Test
    fun `it waits until the server is reached`() = runTest {
        val tailscale = tailscale()
        assertEquals(TailscaleHelp.None, tailscale.help.value)

        tailscale.turnOn()
        runCurrent()
        assertEquals(listOf("turn on"), calls)
        assertEquals(TailscaleHelp.Waiting, tailscale.help.value)

        servers.connection.value = ServerConnection.Checking
        runCurrent()
        assertEquals(TailscaleHelp.Waiting, tailscale.help.value)
        servers.connection.value = ServerConnection.Connected(away, away.toServer("key"))
        runCurrent()
        assertEquals(TailscaleHelp.None, tailscale.help.value)
    }

    @Test
    fun `without a connection in time it needs the user and still notices a later one`() = runTest {
        val tailscale = tailscale()
        tailscale.turnOn()
        advanceTimeBy(DefaultTailscale.TURN_ON_MILLIS + 1)
        assertEquals(TailscaleHelp.NeedsUser, tailscale.help.value)

        servers.connection.value = ServerConnection.Connected(away, away.toServer("key"))
        runCurrent()
        assertEquals(TailscaleHelp.None, tailscale.help.value)
    }

    @Test
    fun `coming back from Tailscale without a connection needs the user sooner`() = runTest {
        val tailscale = tailscale()
        tailscale.turnOn()
        runCurrent()
        visitTailscale()
        assertEquals(TailscaleHelp.Waiting, tailscale.help.value)

        advanceTimeBy(DefaultTailscale.AFTER_RETURN_MILLIS + 1)
        assertEquals(TailscaleHelp.NeedsUser, tailscale.help.value)
    }

    @Test
    fun `opened by the user it waits for as long as they are there`() = runTest {
        val tailscale = tailscale()
        tailscale.turnOn()
        advanceTimeBy(DefaultTailscale.TURN_ON_MILLIS + 1)
        tailscale.open()
        runCurrent()
        assertEquals(TailscaleHelp.Waiting, tailscale.help.value)

        isForeground.value = false
        advanceTimeBy(600_000)
        assertEquals(TailscaleHelp.Waiting, tailscale.help.value)
        isForeground.value = true
        advanceTimeBy(DefaultTailscale.AFTER_RETURN_MILLIS + 1)
        assertEquals(TailscaleHelp.NeedsUser, tailscale.help.value)
    }

    @Test
    fun `a server that does not answer right after Tailscale turned on gets a moment`() = runTest {
        val tailscale = tailscale()
        tailscale.turnOn()
        runCurrent()

        servers.connection.value = lost(AddressFailure.NoAnswer)
        advanceTimeBy(DefaultTailscale.SETTLE_MILLIS - 1)
        assertEquals(TailscaleHelp.Waiting, tailscale.help.value)
        advanceTimeBy(2)
        assertEquals(TailscaleHelp.None, tailscale.help.value)
    }

    private class FakeServers : ServerManager {
        override val connection = MutableStateFlow<ServerConnection>(ServerConnection.Starting)
        override val addresses = MutableStateFlow(emptyList<ServerAddress>())
        override suspend fun connect(address: ServerAddress, identityKey: String) = Unit
        override suspend fun add(address: ServerAddress, identityKey: String) = true
        override suspend fun remove(address: ServerAddress) = Unit
        override suspend fun move(address: ServerAddress, by: Int) = Unit
        override suspend fun forget() = Unit
        override fun tryAgain() = Unit
    }
}
