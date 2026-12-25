package io.projectmagnest.libcommon.paging

import kotlinx.coroutines.CompletableDeferred

/** A row with an identity, so de-duplication can be asserted. */
data class TestItem(val id: String)

/** The query key — a value with equality, exactly as a search screen uses it. */
data class TestKey(val query: String?)

/**
 * A [PageSource] whose every load is answered **by hand**, so a test can hold a request open and act on the pager
 * while it is in flight — which is where the single-flight and generation rules live.
 */
class FakePageSource : PageSource<TestKey, String, TestItem, String> {

    data class Call(val key: TestKey, val position: String?, val pageSize: Int)

    val calls = mutableListOf<Call>()
    private val pending = ArrayDeque<CompletableDeferred<PageLoadOutcome<String, TestItem, String>>>()

    override suspend fun load(key: TestKey, position: String?, pageSize: Int): PageLoadOutcome<String, TestItem, String> {
        calls += Call(key, position, pageSize)
        val deferred = CompletableDeferred<PageLoadOutcome<String, TestItem, String>>()
        pending += deferred
        return deferred.await()
    }

    /** Answers the oldest still-open load. */
    fun respond(outcome: PageLoadOutcome<String, TestItem, String>) {
        pending.removeFirst().complete(outcome)
    }

    fun respondWith(vararg ids: String, next: String? = null, totalCount: Int? = null) =
        respond(PageLoadOutcome.Loaded(Page(items = ids.map(::TestItem), next = next, totalCount = totalCount)))

    fun respondFailure(failure: String) = respond(PageLoadOutcome.Failed(failure))
}
