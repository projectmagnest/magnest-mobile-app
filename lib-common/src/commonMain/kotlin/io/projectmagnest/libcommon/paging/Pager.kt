package io.projectmagnest.libcommon.paging

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The project's paging engine: a small, explicit state machine over "load the page at position P of key K". It does not know what
 * a position is: a page number and an opaque cursor work the same.
 *
 * Deliberately **not** `androidx.paging` (see the spec's ADR on the own pager): that library owns the item
 * stream, the diffing and the UI adapter, and bends badly to a list whose rows are decorated from a second,
 * independent source. This class owns only the page bookkeeping and hands the ViewModel a plain [PagingState]
 * to project into its own `UxState`, like any other data.
 *
 * **The rules, in full** (each one has a test in `PagerTest`):
 *  1. *Single-flight.* At most one load runs. [onLastVisibleIndex] is inert while refreshing, while appending,
 *     once [PagingState.endReached], and while an [PagingState.appendFailure] is pending — a failed append
 *     waits for an explicit [retry] rather than re-firing every time the user nudges the list against a dead
 *     network.
 *  2. *Generation guard.* [submitKey] and [refresh] bump a counter and cancel the running job; a response
 *     stamped with an older generation is dropped. This is what makes live search safe: a page-2 response for
 *     "ab" can never append onto the results for "abc".
 *  3. *An equal key is a no-op.* Typing `abc` → `ab` → `abc` (after debounce) re-requests nothing new.
 *  4. *A new key clears everything first* — items, counter and both failures — so the body shows placeholders and the counter
 *     shows nothing rather than a stale number under a new key. *Reloading the same key keeps the rows* until the new first page
 *     arrives; if it does not arrive, they stay and the failure is a [PagingState.reloadFailure]. Whose list it is therefore belongs
 *     into the key: the server and the signed-in user, not only the search.
 *  5. *An append failure never drops loaded items.* The list stays; the footer explains itself.
 *  6. *The next position is the server's.* An empty page, or a `next` that repeats the position just requested, ends the list even
 *     when the server claims there is more: otherwise a buggy server would spin the pager on one page forever.
 *  7. *A rejected position restarts the list* from its first page, once. If the next append is rejected as well, that is an append
 *     failure like any other, so a server that rejects every cursor gets no endless loop of requests.
 *  8. *A replaced list looks at the scroll position again.* The UI reports a position only when it changes, so after a reload under
 *     an unmoved list nobody else would ask for the page the user is already waiting for.
 *  9. *A reload in place loads as far as the user has scrolled.* [reloadInPlace] asks for page after page and replaces the rows in one
 *     go, so the list never becomes shorter under the user's finger. If any page fails, the old rows stay (rule 4).
 *
 * **Threading.** Every public method must be called from [scope]'s dispatcher (`viewModelScope` ⇒
 * `Dispatchers.Main.immediate`). All mutable bookkeeping is confined to it, which is why there is no lock here.
 *
 * @param itemKey identity of an item, used to drop duplicates an append would otherwise introduce when the
 *   server's ordering shifts under a concurrent insert. `null` disables de-duplication.
 */
class Pager<K : Any, P : Any, T : Any, F : Any>(
    private val scope: CoroutineScope,
    private val config: PagingConfig,
    private val source: PageSource<K, P, T, F>,
    private val itemKey: ((T) -> Any)? = null,
) {

    private val mState = MutableStateFlow(PagingState<T, F>())
    val state: StateFlow<PagingState<T, F>> = mState.asStateFlow()

    /** The key being paged. `null` until the first [submitKey] — nothing loads before then. */
    private var key: K? = null

    /** Bumped by every reset; a load whose stamp no longer matches has been superseded. */
    private var generation = 0

    private var job: Job? = null

    /** The position a subsequent append would ask for. */
    private var next: P? = null

    /** What the UI reported last for this key: checked again when a reload has replaced the list (rule 8). */
    private var lastVisibleIndex = NOT_REPORTED

    /** The current list was loaded because a position was rejected, and no append has succeeded since. */
    private var restarted = false

    /**
     * Points the pager at [newKey] and loads its first page. Does nothing when the key is unchanged, which is
     * what lets a live search call this on every debounced keystroke.
     */
    fun submitKey(newKey: K) {
        if (key == newKey) return
        key = newKey
        restarted = false
        lastVisibleIndex = NOT_REPORTED
        startRefresh(keepRows = false)
    }

    /**
     * Re-loads the current key from its first page (pull-to-refresh, re-read on resume). The loaded rows stay until the answer is
     * here. No-op before the first key.
     */
    fun refresh() {
        if (key == null) return
        restarted = false
        startRefresh(keepRows = true)
    }

    /**
     * Re-loads the current key until at least [rows] rows are there, and only then replaces the list (rule 9). For a list that changed
     * while the user is in the middle of it. No-op before the first key.
     */
    fun reloadInPlace(rows: Int) {
        if (key == null) return
        restarted = false
        startRefresh(keepRows = true, rows = rows)
    }

    /** The user has seen or closed the notice about a failed reload. Does nothing while there are no rows: then it is the body. */
    fun dismissReloadFailure() {
        if (mState.value.reloadFailure != null) mState.value = mState.value.copy(refreshFailure = null)
    }

    /**
     * The UI's only scroll input: the index of the last row the user can currently see. The threshold lives here
     * rather than in the composable so there is exactly one copy of it, and it is unit-tested.
     */
    fun onLastVisibleIndex(index: Int) {
        lastVisibleIndex = index
        appendIfNearEnd()
    }

    private fun appendIfNearEnd() {
        val current = mState.value
        if (current.isRefreshing || current.isAppending || current.endReached) return
        if (current.appendFailure != null || current.items.isEmpty()) return
        if (lastVisibleIndex < current.items.size - config.prefetchDistance) return
        startAppend()
    }

    /**
     * Retries what failed: the append (the button in the footer), otherwise the first page. Does nothing when nothing failed or
     * a load is already running. When both failed, the button of the notice calls [refresh] instead.
     */
    fun retry() {
        val current = mState.value
        when {
            current.isRefreshing || current.isAppending -> Unit
            current.appendFailure != null -> {
                mState.value = current.copy(appendFailure = null)
                startAppend()
            }
            current.refreshFailure != null -> startRefresh(keepRows = true)
            else -> Unit
        }
    }

    private fun startRefresh(keepRows: Boolean, rows: Int = 0) {
        val currentKey = key ?: return
        val stamp = ++generation
        job?.cancel()
        val current = mState.value
        mState.value = if (keepRows && !current.isEmpty) {
            // `next` stays as well: if the reload fails, the old list is still a list and can still grow.
            current.copy(isRefreshing = true, isAppending = false, refreshFailure = null)
        } else {
            // A whole new list: drop the old items, counter and failures rather than showing one key's results under
            // another key's heading.
            next = null
            PagingState(isRefreshing = true)
        }
        job = scope.launch {
            if (rows >
                config.pageSize
            ) {
                loadRows(currentKey, rows, stamp)
            } else {
                load(currentKey, position = null, stamp = stamp, isAppend = false)
            }
        }
    }

    private fun startAppend() {
        val currentKey = key ?: return
        // Deliberately not a new generation: an append supersedes nothing, so a refresh started while it is in
        // flight still wins.
        val stamp = generation
        val position = next ?: return
        mState.value = mState.value.copy(isAppending = true)
        job = scope.launch { load(currentKey, position, stamp, isAppend = true) }
    }

    private suspend fun load(currentKey: K, position: P?, stamp: Int, isAppend: Boolean) {
        val outcome = source.load(currentKey, position, config.pageSize)
        // Superseded while in flight: the answer belongs to a list nobody is looking at any more.
        if (stamp != generation) return
        when (outcome) {
            is PageLoadOutcome.Loaded -> applyPage(outcome.page, position, isAppend)
            is PageLoadOutcome.Failed -> applyFailure(outcome.failure, isAppend)
            is PageLoadOutcome.PositionRejected -> {
                if (isAppend && !restarted) {
                    restarted = true
                    next = null // Dead for good: also a failed restart must not send it again.
                    startRefresh(keepRows = true)
                } else {
                    applyFailure(outcome.failure, isAppend)
                }
            }
        }
    }

    private suspend fun loadRows(currentKey: K, rows: Int, stamp: Int) {
        var items = emptyList<T>()
        var position: P? = null
        var totalCount: Int? = null
        while (true) {
            val outcome = source.load(currentKey, position, config.reloadPageSize)
            if (stamp != generation) return
            when (outcome) {
                is PageLoadOutcome.Failed -> return applyFailure(outcome.failure, isAppend = false)
                is PageLoadOutcome.PositionRejected -> return applyFailure(outcome.failure, isAppend = false)
                is PageLoadOutcome.Loaded -> {
                    val page = outcome.page
                    items = items + deduplicate(items, page.items)
                    totalCount = page.totalCount ?: totalCount
                    val isLast = page.next == null || page.next == position || page.items.isEmpty()
                    if (isLast || items.size >= rows) {
                        return applyPage(page.copy(items = items, totalCount = totalCount), position, isAppend = false)
                    }
                    position = page.next
                }
            }
        }
    }

    private fun applyPage(loaded: Page<P, T>, requested: P?, isAppend: Boolean) {
        val current = mState.value
        val existing = if (isAppend) current.items else emptyList()
        if (isAppend) restarted = false
        next = loaded.next.takeIf { it != requested && loaded.items.isNotEmpty() }
        mState.value = current.copy(
            items = existing + deduplicate(existing, loaded.items),
            totalCount = loaded.totalCount ?: current.totalCount.takeIf { isAppend },
            isRefreshing = false,
            isAppending = false,
            endReached = next == null,
            refreshFailure = null,
            appendFailure = null,
        )
        if (!isAppend) appendIfNearEnd()
    }

    private fun applyFailure(failure: F, isAppend: Boolean) {
        val current = mState.value
        mState.value = if (isAppend) {
            current.copy(isAppending = false, appendFailure = failure)
        } else {
            current.copy(isRefreshing = false, refreshFailure = failure)
        }
    }

    /** Drops rows already loaded, and any repeated within [incoming] itself. */
    private fun deduplicate(existing: List<T>, incoming: List<T>): List<T> {
        val identity = itemKey ?: return incoming
        val seen = existing.mapTo(HashSet(existing.size)) { identity(it) }
        return incoming.filter { seen.add(identity(it)) }
    }

    private companion object {
        const val NOT_REPORTED = -1
    }
}
