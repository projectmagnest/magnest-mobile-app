package io.projectmagnest.connectivity.internal

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import io.projectmagnest.connectivity.NetworkState
import io.projectmagnest.connectivity.support.FakeAppForegroundWatch
import io.projectmagnest.connectivity.support.FakeConnectivityMonitor
import io.projectmagnest.connectivity.support.FakeNetworkStateWatch
import io.projectmagnest.connectivity.support.FakeServerHealthProbe
import io.projectmagnest.connectivity.support.FakeServerProvider
import io.projectmagnest.network.server.Server

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultNetworkStateWatchTest {

    private val home = Server("https://home.example.test/", id = "home")
    private val work = Server("https://work.example.test/", id = "work")
    private val wifi = LinkStatus(connected = true, fingerprint = "wifi")

    private val monitor = FakeConnectivityMonitor()
    private val servers = FakeServerProvider(home)
    private val probe = FakeServerHealthProbe()

    private fun TestScope.watch() =
        DefaultNetworkStateWatch(monitor, servers, probe, CoroutineScope(StandardTestDispatcher(testScheduler))).also { advanceUntilIdle() }

    private suspend fun TestScope.link(link: LinkStatus) {
        monitor.set(link)
        advanceUntilIdle()
    }

    @Test
    fun `starts as unknown`() = runTest {
        assertEquals(NetworkState.UNKNOWN, watch().getCurrentNetworkState())
    }

    @Test
    fun `the probe's answer decides between online and unreachable`() = runTest {
        val watch = watch()
        link(wifi)
        assertEquals(NetworkState.ONLINE, watch.networkState.value)

        probe.reachable = false
        watch.flush()
        advanceUntilIdle()
        assertEquals(NetworkState.SERVER_UNREACHABLE, watch.networkState.value)
    }

    @Test
    fun `no link is offline without a probe`() = runTest {
        val watch = watch()

        link(LinkStatus.NONE)

        assertEquals(NetworkState.OFFLINE, watch.networkState.value)
        assertEquals(emptyList(), probe.asked)
    }

    @Test
    fun `the moment between two networks is not offline`() = runTest {
        val watch = watch()
        link(wifi)
        val seen = mutableListOf<NetworkState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { watch.networkState.toList(seen) }

        monitor.set(LinkStatus.NONE)
        advanceTimeBy(DefaultNetworkStateWatch.LINK_LOSS_SETTLE_MILLIS - 1)
        link(wifi.copy(fingerprint = "wifi again"))

        assertEquals(listOf(NetworkState.ONLINE), seen)
        assertEquals(2, probe.asked.size, "the new network is asked")
    }

    @Test
    fun `a vpn that turns on or off starts a new probe`() = runTest {
        val watch = watch()
        probe.reachable = false
        link(wifi)
        assertEquals(NetworkState.SERVER_UNREACHABLE, watch.networkState.value)

        probe.reachable = true
        link(wifi.copy(fingerprint = "wifi + vpn")) // still connected, but to more than before
        assertEquals(NetworkState.ONLINE, watch.networkState.value)

        probe.reachable = false
        link(wifi)
        assertEquals(NetworkState.SERVER_UNREACHABLE, watch.networkState.value)
    }

    @Test
    fun `without a server nothing is probed`() = runTest {
        servers.current.value = null
        val watch = watch()

        link(wifi)
        assertEquals(NetworkState.UNKNOWN, watch.networkState.value)
        assertEquals(emptyList(), probe.asked)

        link(LinkStatus.NONE)
        assertEquals(NetworkState.OFFLINE, watch.networkState.value, "no network is known without asking anyone")
    }

    @Test
    fun `a selected server is probed and a switch forgets what was known about the old one`() = runTest {
        val watch = watch()
        link(wifi)

        probe.gate = CompletableDeferred()
        servers.current.value = work
        advanceUntilIdle()
        assertEquals(listOf(home, work), probe.asked)
        assertEquals(NetworkState.UNKNOWN, watch.networkState.value)

        probe.gate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(NetworkState.ONLINE, watch.networkState.value)
    }

    @Test
    fun `another address of the same server is probed without a flicker`() = runTest {
        val watch = watch()
        link(wifi)

        probe.gate = CompletableDeferred()
        servers.current.value = home.copy(baseUrl = "http://192.0.2.1/")
        advanceUntilIdle()

        assertEquals("http://192.0.2.1/", probe.asked.last().baseUrl)
        assertEquals(NetworkState.ONLINE, watch.networkState.value)
    }

    @Test
    fun `flush probes again and keeps the value until the fresh answer lands`() = runTest {
        val watch = watch()
        link(wifi)

        probe.reachable = false
        probe.gate = CompletableDeferred()
        watch.flush()
        advanceUntilIdle()
        assertEquals(2, probe.asked.size)
        assertEquals(NetworkState.ONLINE, watch.networkState.value, "no flicker while the probe runs")

        probe.gate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(NetworkState.SERVER_UNREACHABLE, watch.networkState.value)
    }

    @Test
    fun `a burst of flushes costs one probe`() = runTest {
        val watch = watch()
        link(wifi)

        repeat(5) { watch.flush() }
        advanceUntilIdle()

        assertEquals(2, probe.asked.size)
    }

    @Test
    fun `a newer trigger cancels the probe in flight`() = runTest {
        val watch = watch()
        probe.gate = CompletableDeferred() // the first probe hangs
        link(wifi)
        link(LinkStatus.NONE)

        probe.gate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(NetworkState.OFFLINE, watch.networkState.value, "the stale answer never lands")
    }

    @Test
    fun `coming back to the app probes again but the start does not`() = runTest {
        val watch = FakeNetworkStateWatch()
        val foreground = FakeAppForegroundWatch()
        ForegroundReprobe(watch, foreground, CoroutineScope(StandardTestDispatcher(testScheduler))).start()

        foreground.isForeground.value = true
        advanceUntilIdle()
        assertEquals(0, watch.flushes)

        foreground.isForeground.value = false
        advanceUntilIdle()
        foreground.isForeground.value = true
        advanceUntilIdle()
        assertEquals(1, watch.flushes)
    }
}
