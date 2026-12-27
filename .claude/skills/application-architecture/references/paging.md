# Paging — the Pager engine (component: paging)

Server-paginated lists go through `Pager<K, P, T, F>` in `:lib-common` (package `io.projectmagnest.libcommon.paging`).
Spec: `.arch-spec/spec/specs/recommended/paging.md` (PAGE-*), why not AndroidX Paging:
`.arch-spec/spec/specs/decisions/ADR-0001-own-pager-over-paging-library.md`, screen recipe:
`.arch-spec/spec/specs/patterns/paginated-picker.md`. The UI half (scroll trigger, footer) is in the compose-ui
skill's `paging-ui.md`.

Contents: 1. Types · 2. Engine rules · 3. ViewModel wiring · 4. DI · 5. Testing

---

## 1. Types

```kotlin
data class PagingConfig(pageSize = 30, prefetchDistance = 10, reloadPageSize = pageSize)   // require()-validated
data class Page<out P, out T>(items: List<T>, next: P?, totalCount: Int? = null)          // next == null: last page
fun <T> numberedPage(items, requested: Int, hasNext: Boolean, totalCount: Int? = null): Page<Int, T>
sealed interface PageLoadOutcome<out P, out T, out F> { Loaded(page); Failed(failure: F); PositionRejected(failure: F) }
fun interface PageSource<in K, P, out T, out F> {                          // position == null: the first page
    suspend fun load(key: K, position: P?, pageSize: Int): PageLoadOutcome<P, T, F> }
data class PagingState<out T, out F>(items, totalCount, isRefreshing, isAppending, endReached,
                                     refreshFailure: F?, appendFailure: F?) {
    val isEmpty; val firstPageFailure: F?; val reloadFailure: F? }       // refreshFailure without rows / with rows
class Pager<K : Any, P : Any, T : Any, F : Any>(scope, config, source, itemKey: ((T) -> Any)? = null) {
    val state: StateFlow<PagingState<T, F>>
    fun submitKey(newKey: K)            // equal key = no-op; otherwise refresh
    fun refresh()                       // re-load the current key, rows stay meanwhile; no-op before the first key
    fun reloadInPlace(rows: Int)        // re-load at least so many rows, then replace the list in one go
    fun dismissReloadFailure()          // the notice about a failed reload was seen
    fun onLastVisibleIndex(index: Int)  // the only scroll input
    fun retry()                         // retries the failed append, otherwise the failed first page
}
```

## 2. Engine rules

**PAGE-01** — One `Pager` per list on `viewModelScope`; `submitKey(initialKey)` before `uiState`'s eager initial
value. *Why:* state is confined to the scope's dispatcher; a late first key flashes an empty "no results" state.
<!-- origin: arch-spec PAGE-01 -->

**PAGE-02** — Single flight; the only scroll input is `onLastVisibleIndex`, fed by `PagingScrollTrigger`; the
threshold is `PagingConfig.prefetchDistance`. *Why:* one tested copy of the threshold; a trigger computed in
composition fires on every frame of a fling.
<!-- origin: arch-spec PAGE-02 -->

**PAGE-03** — Key change / refresh bumps a generation and cancels the running load; stale responses are dropped.
Keys have value equality; normalise (trim, blank → `null`) and debounce search keys in the VM. *Why:* cancellation
alone lets a response already being applied paint page 2 of "ab" under "abc".
<!-- origin: arch-spec PAGE-03 -->

**PAGE-04** — A new key clears items, counter and failures first; reloading the same key keeps the rows until the new first page is
here. So the server's and the user's id are part of the key. `firstPageFailure` → full-body failure; `reloadFailure` → rows stay,
a notice with `refresh()`; `appendFailure` → rows stay, footer with retry, no further appends until `retry()`. *Why:* stale rows
under a new key mislead, but a failed pull-to-refresh must not take a usable list away; an append that re-fires on every scroll nudge hammers a dead network.
<!-- origin: arch-spec PAGE-04 -->

**PRJ-PAGE-01** — A list that changed under the user is loaded again with `reloadInPlace(rows)`: page after page of `reloadPageSize`, replaced once all are
there; a failure keeps the old rows and their next position. The staggered grid holds on to the first visible image, but may put images
into the other column. *Why:* a first page alone would throw a user who is far down back to the top.
<!-- origin: project -->

**PAGE-05** — `F` is the feature's own sealed failure, mapped inside the `PageSource` lambda from the classified
service result — never an HTTP type. *Why:* errors are classified once in the data layer.
<!-- origin: arch-spec PAGE-05 -->

**PAGE-06** — Pass `itemKey = { it.id }` for lists that can shift between requests. *Why:* offset paging over a live
list repeats rows; duplicate keys also crash a keyed `LazyColumn`.
<!-- origin: arch-spec PAGE-06 -->

**PAGE-08** — The next position is the server's: its cursor, or `numberedPage(…)` counting from the *requested* page. No next position, an
empty page or a repeated position ends the list. A rejected position (`PageLoadOutcome.PositionRejected`) restarts the list once. *Why:*
inferring from `items.size` is wrong for a full last page; a buggy server must not make the pager loop; a dead cursor never works again.
<!-- origin: arch-spec PAGE-08 -->

**PAGE-09** — Row decorations from a second source are derived in `toUxState`, never stored on paged items. *Why:*
stored decorations go stale when the second source changes.
<!-- origin: arch-spec PAGE-09 -->

**PAGE-10** — A `PageSource` may have side effects; the pager ignores a superseded *result* but the call may have
happened. Guard key- or page-dependent side effects in the source. *Why:* cancellation is cooperative.
<!-- origin: arch-spec PAGE-10 -->

## 3. ViewModel wiring

```kotlin
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class OrdersViewModel(
    private val interactor: OrdersInteractor,
    @param:OrdersPaging private val pagingConfig: PagingConfig,
) : BaseViewModel(), OrdersViewModelContract {

    private data class State(val query: String = "") : ViewModelState
    private val mState = MutableStateFlow(State())

    private val pager = Pager<SearchKey, String, Order, OrdersFailure>(   // String: this backend pages by cursor
        scope = viewModelScope,
        config = pagingConfig,
        source = { key, cursor, size ->
            when (val r = interactor.loadPage(key.query, cursor, size)) {
                is OrdersPageResult.Success -> PageLoadOutcome.Loaded(r.page)          // Page(items, next = nextCursor)
                is OrdersPageResult.CursorExpired -> PageLoadOutcome.PositionRejected(OrdersFailure.Unavailable)
                is OrdersPageResult.Failure -> PageLoadOutcome.Failed(r.reason)   // feature-owned
            }
        },
        itemKey = { it.id },
    ).also { it.submitKey(SearchKey(null)) }            // before uiState's initial value (PAGE-01)

    override val uiState = combine(mState, pager.state) { s, p -> s.toUxState(p) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, mState.value.toUxState(pager.state.value))

    init {
        viewModelScope.launch {
            mState.map { SearchKey(it.query.trim().ifEmpty { null }) }
                .distinctUntilChanged()
                .debounce(SEARCH_DEBOUNCE_MILLIS)
                .collect(pager::submitKey)
        }
    }

    override fun onQueryChange(value: String) = mState.upd { copy(query = value) }
    override fun onLastVisibleIndex(index: Int) = pager.onLastVisibleIndex(index)
    override fun onRetry() = pager.retry()
    override fun onRefresh() = pager.refresh()
}
```

A backend with page numbers uses `Pager<SearchKey, Int, …>`, starts with `val page = position ?: 1` and returns
`numberedPage(items, requested = page, hasNext = …)`. With several servers or users, their ids are part of the key (KMP-04).

`toUxState(paging)` maps: `isRefreshing && isEmpty` → loading body; `firstPageFailure != null` → failure body with
retry; `isEmpty && endReached` → empty state; otherwise the rows + `paging` for the footer, a refresh indicator while
`isRefreshing`, and a notice for `reloadFailure` (action `refresh()`, close `dismissReloadFailure()`). Re-read on resume
(UI-13) is `pager.refresh()`.

## 4. DI

**PAGE-07** — `PagingConfig` is provided under a per-screen qualifier in the feature's domain module; what a position is, and the number of
the first page, belong to the `PageSource`. *Why:* each screen tunes its own paging; the first page's number is a fact about one
endpoint.
<!-- origin: arch-spec PAGE-07 -->

```kotlin
@Qualifier annotation class OrdersPaging

@BindingContainer
@ContributesTo(AppScope::class)
object OrdersBindings {
    @Provides @OrdersPaging
    fun provideOrdersPaging(): PagingConfig = PagingConfig(pageSize = 30, prefetchDistance = 10)
}
```

## 5. Testing

**PAGE-13** — Test with a hand-answered fake source (each load awaits a `CompletableDeferred`) and the pager on its
own `CoroutineScope(StandardTestDispatcher(testScheduler))`, cancelled in `finally`. *Why:* in-flight behaviour is
where the rules live; answering by hand makes it deterministic.
<!-- origin: arch-spec PAGE-13 -->

The engine's own suite is `lib-common/src/commonTest/…/paging/PagerTest.kt` + `FakePageSource.kt` — copy the
`pagerTest { source, pager -> }` harness for a VM test. A VM test checks: debounced key → one request (virtual time),
whitespace-only change → none, threshold → exactly one append, append failure → footer + retry re-requests the same
position, a rejected cursor → the first page again, duplicate rows dropped, first-page failure → failure body, reload failure → rows and a notice.
