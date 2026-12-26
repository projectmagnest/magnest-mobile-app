package io.projectmagnest.content

import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.libcommon.paging.Page
import io.projectmagnest.libcommon.paging.PageLoadOutcome
import io.projectmagnest.libcommon.paging.PagingConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOB-CONN-8: when a list with content of the server is loaded again. The library's own tests cover the rest. */
class LiveListTest {

    private val loads = mutableListOf<Pair<String?, CompletableDeferred<PageLoadOutcome<String, Int, String>>>>()
    private var besides = 0

    private fun list(restored: Int? = null) = LiveList<String, Int, String>(
        scope = CoroutineScope(Dispatchers.Main),
        config = PagingConfig(pageSize = 10, prefetchDistance = 2),
        source = { _, position, _ -> CompletableDeferred<PageLoadOutcome<String, Int, String>>().also { loads += position to it }.await() },
        itemKey = { it },
        rowsBesides = { besides },
    ).also {
        restored?.let(it::restore)
        it.onContact(ServerContact(1))
        it.show("a")
    }

    private fun answer(items: IntRange, next: String?) = loads.last().second.complete(PageLoadOutcome.Loaded(Page(items.toList(), next)))

    @Test
    fun `the first contact loads nothing twice and every later one loads again`() = runMainTest {
        val list = list()
        answer(0..2, null)
        assertEquals(1, loads.size)

        list.onContact(ServerContact(1, isLost = true))
        assertEquals(1, loads.size)
        list.onContact(ServerContact(2))

        assertEquals(2, loads.size)
        assertFalse(list.state.value.isRefreshing, "nobody pulled")
        assertEquals(2, list.state.value.contactTimes)
    }

    @Test
    fun `far down a reload waits unless other rows hold the place`() = runMainTest {
        val list = list()
        answer(0..9, "b")
        list.onLastVisibleIndex(9)
        answer(10..19, "c")
        list.onLastVisibleIndex(12)

        besides = 13
        list.onContact(ServerContact(2))
        assertEquals(3, loads.size)
        answer(0..9, "b")

        besides = 0
        list.onLastVisibleIndex(12)
        answer(10..19, "c")
        val before = loads.size
        list.onContact(ServerContact(3))
        assertEquals(before, loads.size)
        list.onLastVisibleIndex(9)
        assertEquals(before + 1, loads.size)
    }

    @Test
    fun `a failure is worth a message until it is seen and not while the server is lost`() = runMainTest {
        val list = list()
        loads.last().second.complete(PageLoadOutcome.Failed("no"))
        assertEquals("no", list.state.value.unseenFailure)

        list.onContact(ServerContact(1, isLost = true))
        assertNull(list.state.value.unseenFailure)
        list.onContact(ServerContact(1))
        list.dismissNotice()
        assertNull(list.state.value.unseenFailure)

        list.refresh()
        assertTrue(list.state.value.isRefreshing)
    }

    /** The grid survives that Android closes the app. */
    @Test
    fun `the old place is loaded again before the list is shown`() = runMainTest {
        val list = list(restored = 14)
        assertTrue(list.state.value.isRestoring)
        // The server is found only now: that must not lead back to the top.
        list.onContact(ServerContact(2))
        answer(0..9, "b")
        assertTrue(list.state.value.isRestoring)

        answer(10..19, "c")

        assertFalse(list.state.value.isRestoring)
        assertEquals(20, list.state.value.paging.items.size)
        assertEquals(listOf(null, "b"), loads.map { it.first }.distinct())
    }

    @Test
    fun `a list that became shorter is shown as it is`() = runMainTest {
        val list = list(restored = 14)
        answer(0..3, null)

        assertFalse(list.state.value.isRestoring)
    }
}
