# Paging UI — scroll trigger and footer items (component: paging)

The Compose half of the `paging` component, in `:lib-ui` (package `io.projectmagnest.libui.ui.compose.paging`).
The engine (`Pager`, `PagingState`) is described in the application-architecture skill's `paging.md`. Spec:
`.arch-spec/spec/specs/recommended/paging.md` (PAGE-11, PAGE-12).

## Pieces

| API | Use |
|---|---|
| `PagingScrollTrigger(listState, onLastVisibleIndex)` | reports the last visible index to `Pager.onLastVisibleIndex` (via the VM); draws nothing |
| `LazyListScope.pagingFooter(state, loadingText, errorText, retryText, onRetry)` | the footer item chosen from `PagingState`: loading while appending, retry on append failure, nothing otherwise |
| `MagnestPagingLoadingItem(text)` | tinted band with `MagnestLoader` + label |
| `MagnestPagingRetryItem(message, actionText, onRetry)` | error band with a `MagnestButton` (Negative, refresh icon) |

Both `PagingScrollTrigger` and `pagingFooter` also exist for a grid with columns of their own (`LazyStaggeredGridState`,
`LazyStaggeredGridScope`); the footer then takes the full width.

**PRJ-UI-02** — A list that can get new rows **above** its first one calls `requestScrollToItem(0)` in composition while it is at the very top
(see `MagnestImageGrid`). *Why:* a lazy list with keys holds on to the row it shows first, so what is new would arrive unseen above it.
<!-- origin: project -->

## Screen shape

```kotlin
val listState = rememberLazyListState()
when {
    paging.firstPageFailure != null -> MagnestBlockingMessageScreen(/* failure + retry */)   // not a footer
    paging.isRefreshing && paging.isEmpty -> MagnestLoadingFrame()
    paging.isEmpty && paging.endReached -> EmptyState()
    else -> LazyColumn(state = listState) {
        items(uiState.rows, key = { it.id }) { row -> OrderRow(row) }
        pagingFooter(
            state = paging,
            loadingText = stringResource(Res.string.orders_loading_more),
            errorText = stringResource(Res.string.orders_load_more_failed),
            retryText = stringResource(Res.string.orders_retry),
            onRetry = onRetry,
        )
    }
}
PagingScrollTrigger(listState = listState, onLastVisibleIndex = onLastVisibleIndex)
```

## Rules

**PAGE-11** — The footer is the **last** `LazyColumn` item with one stable key (`pagingFooter` does this); first-page
loading / failure / empty use the screen's normal body states. *Why:* one key keeps the scroll position when the
footer swaps loading ↔ retry; a footer for a first-page failure would sit under an empty list.
<!-- origin: arch-spec PAGE-11 -->

**PAGE-12** — Footer copy comes from the feature's strings; the look comes from theme tokens only. *Why:* features own
their copy; a redesign changes one file.
<!-- origin: arch-spec PAGE-12 -->

- A failed reload (`paging.reloadFailure`) is a notice over the rows, not a body state: `refresh()` as its action,
  `dismissReloadFailure()` when closed.
- Key rows by their id (`items(rows, key = { it.id })`) — the pager's `itemKey` de-duplication guarantees unique keys.
- Pass the VM's `onLastVisibleIndex` method reference; the trigger keeps the latest lambda without restarting.
- Previews: render the content composable with literal `PagingState`s (appending, append failure, end reached), one
  preview each, at the reference device size.
