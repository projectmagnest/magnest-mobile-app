package io.projectmagnest.libcommon.paging

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The paging engine's behaviour, invariant by invariant (see [Pager]'s KDoc for the numbered rules).
 *
 * Loads are answered **by hand**, so "what happens while a request is still in flight" — where the
 * single-flight and generation rules actually earn their keep — is expressible rather than a matter of
 * timing luck. The pager gets its own scope over the test's scheduler so a test may legitimately end
 * with a load still open; [pagerTest] cancels it afterwards.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PagerTest {

    private val defaultConfig = PagingConfig(pageSize = 3, prefetchDistance = 1)

    private fun pagerTest(
        config: PagingConfig = defaultConfig,
        itemKey: ((TestItem) -> Any)? = { it.id },
        body: suspend TestScope.(FakePageSource, Pager<TestKey, String, TestItem, String>) -> Unit,
    ) = runTest(StandardTestDispatcher()) {
        val source = FakePageSource()
        val pagerScope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val pager = Pager(scope = pagerScope, config = config, source = source, itemKey = itemKey)
        try {
            body(source, pager)
        } finally {
            pagerScope.cancel()
        }
    }

    // region loading the first page

    @Test
    fun `nothing loads before a key is submitted`() = pagerTest { source, pager ->
        pager.refresh()
        pager.onLastVisibleIndex(0)
        advanceUntilIdle()

        assertTrue(source.calls.isEmpty())
    }

    @Test
    fun `submitting a key loads its first page with the configured size`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        assertTrue(pager.state.value.isRefreshing)

        source.respondWith("a", "b", totalCount = 2)
        advanceUntilIdle()

        assertEquals(listOf(FakePageSource.Call(TestKey(null), null, 3)), source.calls)
        with(pager.state.value) {
            assertEquals(listOf(TestItem("a"), TestItem("b")), items)
            assertEquals(2, totalCount)
            assertFalse(isRefreshing)
            assertTrue(endReached)
        }
    }

    @Test
    fun `an equal key is a no-op`() = pagerTest { source, pager ->
        pager.submitKey(TestKey("abc"))
        advanceUntilIdle()
        source.respondWith("a")
        advanceUntilIdle()

        pager.submitKey(TestKey("abc"))
        advanceUntilIdle()

        assertEquals(1, source.calls.size)
    }

    @Test
    fun `a first-page failure is a refresh failure and leaves the list empty`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondFailure("boom")
        advanceUntilIdle()

        with(pager.state.value) {
            assertEquals("boom", refreshFailure)
            assertNull(appendFailure)
            assertFalse(isRefreshing)
            assertTrue(items.isEmpty())
        }
    }

    // endregion

    // region appending

    @Test
    fun `crossing the threshold appends exactly one page`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith("a", "b", "c", next = "c2")
        advanceUntilIdle()

        // size 3, prefetchDistance 1 -> the trigger index is 2.
        pager.onLastVisibleIndex(1)
        advanceUntilIdle()
        assertEquals(1, source.calls.size)

        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        assertEquals(2, source.calls.size)
        assertEquals("c2", source.calls.last().position)
        assertTrue(pager.state.value.isAppending)

        // A second trigger while the append is in flight must not start another one.
        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        assertEquals(2, source.calls.size)

        source.respondWith("d", "e")
        advanceUntilIdle()

        with(pager.state.value) {
            assertEquals(listOf("a", "b", "c", "d", "e"), items.map { it.id })
            assertFalse(isAppending)
            assertTrue(endReached)
        }
    }

    @Test
    fun `no append once the end is reached`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith("a", "b", "c")
        advanceUntilIdle()

        pager.onLastVisibleIndex(2)
        advanceUntilIdle()

        assertEquals(1, source.calls.size)
    }

    @Test
    fun `an empty page ends the list even when the server claims there is more`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith(next = "c2")
        advanceUntilIdle()

        assertTrue(pager.state.value.endReached)
        pager.onLastVisibleIndex(0)
        advanceUntilIdle()
        assertEquals(1, source.calls.size)
    }

    @Test
    fun `a failed append keeps the loaded items and blocks further appends until retried`() =
        pagerTest { source, pager ->
            pager.submitKey(TestKey(null))
            advanceUntilIdle()
            source.respondWith("a", "b", "c", next = "c2")
            advanceUntilIdle()

            pager.onLastVisibleIndex(2)
            advanceUntilIdle()
            source.respondFailure("offline")
            advanceUntilIdle()

            with(pager.state.value) {
                assertEquals("offline", appendFailure)
                assertNull(refreshFailure)
                assertEquals(3, items.size)
            }

            // Jiggling the list must not re-fire the request.
            repeat(5) { pager.onLastVisibleIndex(2) }
            advanceUntilIdle()
            assertEquals(2, source.calls.size)

            pager.retry()
            advanceUntilIdle()
            assertEquals(3, source.calls.size)
            assertEquals("c2", source.calls.last().position)
            assertNull(pager.state.value.appendFailure)

            source.respondWith("d")
            advanceUntilIdle()
            assertEquals(listOf("a", "b", "c", "d"), pager.state.value.items.map { it.id })
        }

    @Test
    fun `retry re-runs the first page when that is what failed`() = pagerTest { source, pager ->
        pager.submitKey(TestKey("xyz"))
        advanceUntilIdle()
        source.respondFailure("boom")
        advanceUntilIdle()

        pager.retry()
        advanceUntilIdle()

        assertEquals(2, source.calls.size)
        assertEquals(FakePageSource.Call(TestKey("xyz"), null, 3), source.calls.last())
        assertTrue(pager.state.value.isRefreshing)
    }

    @Test
    fun `retry does nothing when nothing failed`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith("a")
        advanceUntilIdle()

        pager.retry()
        advanceUntilIdle()

        assertEquals(1, source.calls.size)
    }

    // endregion

    // region the generation guard — live search

    @Test
    fun `a page arriving after the key changed is dropped`() = pagerTest { source, pager ->
        pager.submitKey(TestKey("ab"))
        advanceUntilIdle()

        // The user keeps typing before the first answer lands.
        pager.submitKey(TestKey("abc"))
        advanceUntilIdle()

        // Answer the *stale* request first, then the live one.
        source.respondWith("stale-1", "stale-2")
        advanceUntilIdle()
        assertTrue(pager.state.value.items.isEmpty(), "a superseded page must not land")

        source.respondWith("fresh-1")
        advanceUntilIdle()
        assertEquals(listOf("fresh-1"), pager.state.value.items.map { it.id })
    }

    @Test
    fun `a page-2 response cannot append onto a newer key's results`() = pagerTest { source, pager ->
        pager.submitKey(TestKey("ab"))
        advanceUntilIdle()
        source.respondWith("a", "b", "c", next = "c2")
        advanceUntilIdle()

        pager.onLastVisibleIndex(2) // append for "ab" goes out
        advanceUntilIdle()
        pager.submitKey(TestKey("abc")) // …and is superseded mid-flight
        advanceUntilIdle()

        source.respondWith("old-page-2")
        advanceUntilIdle()
        assertTrue(pager.state.value.items.isEmpty())

        source.respondWith("new-a")
        advanceUntilIdle()
        assertEquals(listOf("new-a"), pager.state.value.items.map { it.id })
    }

    @Test
    fun `a stale failure cannot mark the new key as failed`() = pagerTest { source, pager ->
        pager.submitKey(TestKey("ab"))
        advanceUntilIdle()
        pager.submitKey(TestKey("abc"))
        advanceUntilIdle()

        source.respondFailure("stale boom")
        advanceUntilIdle()

        assertNull(pager.state.value.refreshFailure)
        assertTrue(pager.state.value.isRefreshing)
    }

    @Test
    fun `a new key clears items counter and failures before loading`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith("a", "b", next = "c2", totalCount = 40)
        advanceUntilIdle()

        pager.submitKey(TestKey("xyz"))
        advanceUntilIdle()

        with(pager.state.value) {
            assertTrue(items.isEmpty())
            assertNull(totalCount)
            assertNull(refreshFailure)
            assertNull(appendFailure)
            assertTrue(isRefreshing)
            assertFalse(endReached)
        }
    }

    @Test
    fun `an append cannot start while the first page is still loading`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()

        pager.onLastVisibleIndex(99)
        advanceUntilIdle()

        assertEquals(1, source.calls.size)
    }

    /**
     * The [PageSource] contract a source with side effects depends on: the pager promises to ignore a superseded
     * *result*, not to refrain from having called the source. Both loads run; only the live one lands.
     */
    @Test
    fun `a superseded load may still have run but its result is ignored`() = pagerTest { source, pager ->
        pager.submitKey(TestKey("a"))
        advanceUntilIdle()
        pager.submitKey(TestKey("ab"))
        advanceUntilIdle()

        assertEquals(listOf(TestKey("a"), TestKey("ab")), source.calls.map { it.key })

        source.respondWith("stale")
        advanceUntilIdle()
        assertTrue(pager.state.value.items.isEmpty())
    }

    // endregion

    // region reloading the same key

    /** A list of three rows with a cursor, as the user sees it before a reload. */
    private suspend fun TestScope.loadedList(source: FakePageSource, pager: Pager<TestKey, String, TestItem, String>) {
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith("a", "b", "c", next = "c2", totalCount = 40)
        advanceUntilIdle()
    }

    @Test
    fun `a reload keeps the rows until the new first page replaces them`() = pagerTest { source, pager ->
        loadedList(source, pager)

        pager.refresh()
        advanceUntilIdle()
        with(pager.state.value) {
            assertTrue(isRefreshing)
            assertEquals(3, items.size)
            assertEquals(40, totalCount)
        }

        source.respondWith("x", "a")
        advanceUntilIdle()
        with(pager.state.value) {
            assertEquals(listOf("x", "a"), items.map { it.id })
            assertNull(totalCount, "the old list's counter is not the new list's")
            assertFalse(isRefreshing)
        }
    }

    @Test
    fun `a failed reload keeps a usable list and reports a notice`() = pagerTest { source, pager ->
        loadedList(source, pager)
        pager.refresh()
        advanceUntilIdle()
        source.respondFailure("offline")
        advanceUntilIdle()

        with(pager.state.value) {
            assertEquals(3, items.size)
            assertEquals("offline", reloadFailure)
            assertNull(firstPageFailure, "there is a list, so the body is not a failure")
        }
        pager.dismissReloadFailure()
        assertNull(pager.state.value.reloadFailure)

        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        assertEquals("c2", source.calls.last().position, "the old list can still grow")
    }

    @Test
    fun `a failed first page cannot be dismissed`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondFailure("boom")
        advanceUntilIdle()

        pager.dismissReloadFailure()

        assertEquals("boom", pager.state.value.firstPageFailure)
    }

    @Test
    fun `a new key during a reload clears the rows`() = pagerTest { source, pager ->
        loadedList(source, pager)
        pager.refresh()
        advanceUntilIdle()

        pager.submitKey(TestKey("another user or server"))
        advanceUntilIdle()

        assertTrue(pager.state.value.items.isEmpty())
    }

    @Test
    fun `a reload under an unmoved list asks for the page it interrupted`() = pagerTest { source, pager ->
        loadedList(source, pager)
        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        pager.refresh() // supersedes the append; the user does not scroll again
        advanceUntilIdle()

        source.respondWith("late page 2")
        advanceUntilIdle()
        source.respondWith("a", "b", "c", next = "n2")
        advanceUntilIdle()

        assertEquals("n2", source.calls.last().position)
        assertTrue(pager.state.value.isAppending)
    }

    @Test
    fun `after a failed append and a failed reload retry continues the append`() = pagerTest { source, pager ->
        loadedList(source, pager)
        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        source.respondFailure("offline")
        advanceUntilIdle()
        pager.refresh()
        advanceUntilIdle()
        source.respondFailure("still offline")
        advanceUntilIdle()

        pager.retry()
        advanceUntilIdle()

        assertEquals("c2", source.calls.last().position)
    }

    // endregion

    // region de-duplication and the counter

    @Test
    fun `an appended page drops rows already loaded`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith("a", "b", "c", next = "c2")
        advanceUntilIdle()

        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        // The server's ordering shifted under a concurrent insert: "c" comes back a second time.
        source.respondWith("c", "d", "d")
        advanceUntilIdle()

        assertEquals(listOf("a", "b", "c", "d"), pager.state.value.items.map { it.id })
    }

    @Test
    fun `without an item key duplicates are kept`() = pagerTest(itemKey = null) { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith("a", "b", "c", next = "c2")
        advanceUntilIdle()
        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        source.respondWith("c")
        advanceUntilIdle()

        assertEquals(listOf("a", "b", "c", "c"), pager.state.value.items.map { it.id })
    }

    @Test
    fun `the counter follows the latest page so a drifting total self-corrects`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith("a", "b", "c", next = "c2", totalCount = 40)
        advanceUntilIdle()
        assertEquals(40, pager.state.value.totalCount)

        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        source.respondWith("d", totalCount = 41)
        advanceUntilIdle()

        assertEquals(41, pager.state.value.totalCount)
    }

    @Test
    fun `a backend that counts only on the first page keeps its counter`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith("a", "b", "c", next = "c2", totalCount = 40)
        advanceUntilIdle()
        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        source.respondWith("d")
        advanceUntilIdle()

        assertEquals(40, pager.state.value.totalCount)
    }

    // endregion

    // region positions

    @Test
    fun `a cursor that leads back to the page just requested ends the list`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith("a", "b", "c", next = "c2")
        advanceUntilIdle()
        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        source.respondWith("d", next = "c2")
        advanceUntilIdle()

        assertTrue(pager.state.value.endReached)
    }

    @Test
    fun `a rejected cursor restarts the list from its first page`() = pagerTest { source, pager ->
        pager.submitKey(TestKey("q"))
        advanceUntilIdle()
        source.respondWith("a", "b", "c", next = "c2")
        advanceUntilIdle()
        pager.onLastVisibleIndex(2)
        advanceUntilIdle()

        source.respond(PageLoadOutcome.PositionRejected("cursor expired"))
        advanceUntilIdle()

        assertEquals(FakePageSource.Call(TestKey("q"), null, 3), source.calls.last())
        assertTrue(pager.state.value.isRefreshing)
        assertEquals(3, pager.state.value.items.size, "the rows stay until the restarted list is here")
        source.respondWith("x", "a")
        advanceUntilIdle()
        assertEquals(listOf("x", "a"), pager.state.value.items.map { it.id })
        assertNull(pager.state.value.appendFailure)
    }

    @Test
    fun `a server that rejects every cursor is not asked in a loop`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        repeat(2) {
            source.respondWith("a", "b", "c", next = "c2")
            advanceUntilIdle()
            pager.onLastVisibleIndex(2)
            advanceUntilIdle()
            source.respond(PageLoadOutcome.PositionRejected("cursor expired"))
            advanceUntilIdle()
        }

        assertEquals("cursor expired", pager.state.value.appendFailure)
        assertEquals(3, pager.state.value.items.size)
        assertEquals(4, source.calls.size)
    }

    @Test
    fun `a rejected cursor is not sent again when the restart fails`() = pagerTest { source, pager ->
        loadedList(source, pager)
        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        source.respond(PageLoadOutcome.PositionRejected("cursor expired"))
        advanceUntilIdle()
        source.respondFailure("offline")
        advanceUntilIdle()

        pager.onLastVisibleIndex(1)
        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        assertEquals(3, source.calls.size)

        pager.retry()
        advanceUntilIdle()
        assertNull(source.calls.last().position)
        assertEquals(4, source.calls.size)
    }

    @Test
    fun `a rejection of the first page is a refresh failure`() = pagerTest { source, pager ->
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respond(PageLoadOutcome.PositionRejected("nonsense"))
        advanceUntilIdle()

        assertEquals("nonsense", pager.state.value.refreshFailure)
        assertEquals(1, source.calls.size)
    }

    @Test
    fun `numbered pages follow the requested number`() {
        assertEquals(3, numberedPage(listOf("a"), requested = 2, hasNext = true).next)
        assertNull(numberedPage(listOf("a"), requested = 2, hasNext = false).next)
    }

    // endregion

    // region reloading in place

    @Test
    fun `a reload in place replaces the rows only when all of them are there`() = pagerTest { source, pager ->
        loadSix(source, pager)

        pager.reloadInPlace(rows = 5)
        advanceUntilIdle()
        source.respondWith("new", "a", "b", next = "n2")
        advanceUntilIdle()
        assertEquals(listOf("a", "b", "c", "d", "e", "f"), pager.state.value.items.map { it.id })

        source.respondWith("d", "e", "f", next = "n3")
        advanceUntilIdle()

        with(pager.state.value) {
            assertEquals(listOf("new", "a", "b", "d", "e", "f"), items.map { it.id })
            assertFalse(isRefreshing)
            assertFalse(endReached)
        }
        pager.onLastVisibleIndex(5)
        advanceUntilIdle()
        assertEquals("n3", source.calls.last().position)
    }

    @Test
    fun `a reload in place that fails half way keeps the old rows and their next page`() = pagerTest { source, pager ->
        loadSix(source, pager)

        pager.reloadInPlace(rows = 5)
        advanceUntilIdle()
        source.respondWith("new", "a", "b", next = "n2")
        advanceUntilIdle()
        source.respondFailure("gone")
        advanceUntilIdle()

        assertEquals(6, pager.state.value.items.size)
        assertEquals("gone", pager.state.value.reloadFailure)
        pager.onLastVisibleIndex(5)
        advanceUntilIdle()
        assertEquals("p3", source.calls.last().position)
    }

    @Test
    fun `a reload in place ends with a list that became shorter`() = pagerTest { source, pager ->
        loadSix(source, pager)

        pager.reloadInPlace(rows = 6)
        advanceUntilIdle()
        source.respondWith("a", "b")
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), pager.state.value.items.map { it.id })
        assertTrue(pager.state.value.endReached)
    }

    @Test
    fun `a second reload in place drops the pages of the first one`() = pagerTest { source, pager ->
        loadSix(source, pager)
        pager.reloadInPlace(rows = 5)
        advanceUntilIdle()
        source.respondWith("old", "a", "b", next = "n2")
        advanceUntilIdle()

        pager.reloadInPlace(rows = 5)
        advanceUntilIdle()
        source.respondWith("late", next = null)
        source.respondWith("x", "y", "z", next = null)
        advanceUntilIdle()

        assertEquals(listOf("x", "y", "z"), pager.state.value.items.map { it.id })
    }

    private fun TestScope.loadSix(source: FakePageSource, pager: Pager<TestKey, String, TestItem, String>) {
        pager.submitKey(TestKey(null))
        advanceUntilIdle()
        source.respondWith("a", "b", "c", next = "p2")
        advanceUntilIdle()
        pager.onLastVisibleIndex(2)
        advanceUntilIdle()
        source.respondWith("d", "e", "f", next = "p3")
        advanceUntilIdle()
    }

    // endregion
}
