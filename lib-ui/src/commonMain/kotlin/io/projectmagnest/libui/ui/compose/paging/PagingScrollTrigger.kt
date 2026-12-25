package io.projectmagnest.libui.ui.compose.paging

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull

/**
 * Reports the index of the **last visible row** to [onLastVisibleIndex], which is the only scroll input
 * `io.projectmagnest.libcommon.paging.Pager` needs — the "how close to the end is close enough" threshold lives in
 * `PagingConfig`, so there is exactly one copy of it and it is unit-tested.
 *
 * Built on `snapshotFlow` + `distinctUntilChanged` rather than a `derivedStateOf` read inside composition: the
 * trigger must fire as a **side effect** of scrolling, not as part of laying out a frame, and it must not do work
 * on every one of the frames a fling produces.
 *
 * Place it anywhere inside the composable that owns [listState]; it draws nothing.
 */
@Composable
fun PagingScrollTrigger(
    listState: LazyListState,
    onLastVisibleIndex: (Int) -> Unit,
) {
    ReportLastVisible(listState, { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }, onLastVisibleIndex)
}

/** The same for a grid with columns of their own. The last visible item is the one with the highest index, in whichever column. */
@Composable
fun PagingScrollTrigger(
    gridState: LazyStaggeredGridState,
    onLastVisibleIndex: (Int) -> Unit,
) {
    ReportLastVisible(gridState, { gridState.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index } }, onLastVisibleIndex)
}

@Composable
private fun ReportLastVisible(state: Any, lastVisible: () -> Int?, onLastVisibleIndex: (Int) -> Unit) {
    // rememberUpdatedState so a recomposition with a new lambda is picked up without restarting the effect (which
    // would re-emit the current index and re-trigger a load already in flight).
    val latestCallback by rememberUpdatedState(onLastVisibleIndex)
    LaunchedEffect(state) {
        snapshotFlow(lastVisible)
            .filterNotNull()
            .distinctUntilChanged()
            .collect { latestCallback(it) }
    }
}
