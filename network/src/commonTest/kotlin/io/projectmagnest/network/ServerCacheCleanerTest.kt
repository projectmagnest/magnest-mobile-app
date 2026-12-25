package io.projectmagnest.network

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerCache
import io.projectmagnest.network.server.ServerCacheCleaner
import io.projectmagnest.network.support.FakeServerProvider
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ServerCacheCleanerTest {

    private class CountingCache(private val broken: Boolean = false) : ServerCache {
        var clears = 0
        override suspend fun clear() {
            clears++
            if (broken) error("disk full")
        }
    }

    private val a = Server("https://a.example.test/", id = "a")
    private val servers = FakeServerProvider(server = null)
    private val broken = CountingCache(broken = true)
    private val cache = CountingCache()

    private fun TestScope.startCleaner() =
        ServerCacheCleaner(servers, linkedSetOf(broken, cache), CoroutineScope(UnconfinedTestDispatcher(testScheduler))).start()

    @Test
    fun `learning the first server clears nothing`() = runTest {
        startCleaner()

        servers.current.value = a

        assertEquals(0, cache.clears)
    }

    @Test
    fun `a new address of the same server clears nothing`() = runTest {
        servers.current.value = a
        startCleaner()

        servers.current.value = Server("https://b.example.test/", id = "a")

        assertEquals(0, cache.clears)
    }

    @Test
    fun `leaving a server clears every cache even when one of them fails`() = runTest {
        servers.current.value = a
        startCleaner()

        servers.current.value = Server("https://b.example.test/", id = "b")
        assertEquals(1, broken.clears)
        assertEquals(1, cache.clears)

        servers.current.value = null
        assertEquals(2, cache.clears)
    }
}
