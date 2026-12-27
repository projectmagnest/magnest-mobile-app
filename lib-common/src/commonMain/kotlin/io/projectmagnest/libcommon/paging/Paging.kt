package io.projectmagnest.libcommon.paging

/**
 * How a paginated list is fetched and when the next page is asked for.
 *
 * A plain data class rather than constants so every call site can tune it, and so a feature can provide its
 * own instance through DI under a per-screen qualifier (`@Provides @OrdersPaging fun …(): PagingConfig`).
 *
 * @param pageSize how many items one request asks for.
 * @param prefetchDistance how close to the end of the loaded list the user must scroll before the next page is
 *   requested, in items. `10` means "start loading when the 10th-from-last row becomes visible".
 * @param reloadPageSize how many items one request asks for when a long list is loaded again in place: the most the server gives.
 */
data class PagingConfig(
    val pageSize: Int = DEFAULT_PAGE_SIZE,
    val prefetchDistance: Int = DEFAULT_PREFETCH_DISTANCE,
    val reloadPageSize: Int = pageSize,
) {
    init {
        require(pageSize > 0) { "pageSize must be positive, was $pageSize" }
        require(reloadPageSize >= pageSize) { "reloadPageSize must not be below pageSize, was $reloadPageSize" }
        require(prefetchDistance >= 0) { "prefetchDistance must not be negative, was $prefetchDistance" }
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 30
        const val DEFAULT_PREFETCH_DISTANCE = 10
    }
}

/**
 * One page of a list.
 *
 * @param next where the following page starts, exactly as the server gave it, or `null` when this is the last one. Never inferred
 *   from `items.size == pageSize`: the two disagree whenever the last page happens to be full. For numbered pages use
 *   [numberedPage].
 * @param totalCount the number of items matching the current key **across all pages** — what an "N results" counter must show;
 *   `null` when the answer does not say. A backend that counts only on the first page keeps the counter it gave there.
 */
data class Page<out P, out T>(
    val items: List<T>,
    val next: P?,
    val totalCount: Int? = null,
)

/**
 * A [Page] of a backend with page **numbers**. The next page follows from the one that was [requested], never from the number the
 * server echoes: a wrong echo must not make the pager skip or repeat a page.
 */
fun <T> numberedPage(items: List<T>, requested: Int, hasNext: Boolean, totalCount: Int? = null): Page<Int, T> =
    Page(items = items, next = if (hasNext) requested + 1 else null, totalCount = totalCount)

/**
 * The outcome of loading one page.
 *
 * The failure type is the **feature's own**, never an HTTP type: classification happens in the feature's service
 * (DATA rules), and the pager only carries the verdict through to the ViewModel, which maps it to a notice or a
 * footer.
 */
sealed interface PageLoadOutcome<out P, out T, out F> {
    data class Loaded<P, T>(val page: Page<P, T>) : PageLoadOutcome<P, T, Nothing>
    data class Failed<F>(val failure: F) : PageLoadOutcome<Nothing, Nothing, F>

    /**
     * The server no longer accepts the position: a cursor that expired, or that belongs to an older version of the list. Asking
     * again with it can never work, so the pager loads the list from the beginning.
     *
     * @param failure shown if that does not help either: the server also rejects the request without a position, or the next one.
     */
    data class PositionRejected<F>(val failure: F) : PageLoadOutcome<Nothing, Nothing, F>
}

/**
 * Where pages come from.
 *
 * @param K the query key — a search string, a filter object, anything with value equality. Changing it restarts
 *   the list from its first page; submitting an equal one does nothing.
 * @param P how this backend names a position: `String` for an opaque cursor, `Int` for a page number. `null` asks for the first
 *   page, so a source over page numbers starts with `val page = position ?: 1` (or `0`, whatever the backend counts from).
 *
 * **A source may have side effects.** [Pager] promises only to ignore the *result* of a superseded load, not to
 * refrain from calling it — a load that is cancelled or outdated may already have written something (a cache, a
 * "last seen" marker). That is safe when the side effect depends on neither the key nor the position; if it does,
 * guard it in the source.
 */
fun interface PageSource<in K : Any, P : Any, out T : Any, out F : Any> {
    suspend fun load(key: K, position: P?, pageSize: Int): PageLoadOutcome<P, T, F>
}

/**
 * Everything a paginated list renders from.
 *
 * The failures are separate because they mean different things to the user: [firstPageFailure] is "there is no
 * list", which replaces the body; [reloadFailure] is "this list may be out of date", a notice over it; [appendFailure] is "there is more, but it could not be fetched", which is a
 * footer under a list that is still perfectly usable.
 */
data class PagingState<out T, out F>(
    val items: List<T> = emptyList(),
    val totalCount: Int? = null,
    /** The first page is in flight: the body shows placeholders while [isEmpty], otherwise the rows with a refresh indicator. */
    val isRefreshing: Boolean = false,
    /** A subsequent page is in flight — the list gets a loading footer. */
    val isAppending: Boolean = false,
    /** The server said there is nothing after what is loaded. No further append will be attempted. */
    val endReached: Boolean = false,
    /** The first page could not be loaded. Read it as [firstPageFailure] or [reloadFailure]. */
    val refreshFailure: F? = null,
    val appendFailure: F? = null,
) {
    /** `true` while nothing is loaded for the current key (before the first page, or an empty result). */
    val isEmpty: Boolean get() = items.isEmpty()

    /** There is nothing to show because the first page failed: the screen's full-body failure. */
    val firstPageFailure: F? get() = refreshFailure.takeIf { isEmpty }

    /** The rows are still the ones from before a failed reload: a notice, never a full-body failure. */
    val reloadFailure: F? get() = refreshFailure.takeIf { !isEmpty }
}
