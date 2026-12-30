package io.projectmagnest.images.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.theme.MagnestTheme

/**
 * Selecting images in the grid (MOB-LIB-4). A long press begins it, and dragging on from there selects everything between.
 *
 * @param isActive a tap selects instead of opening. It can be active with nothing selected yet.
 * @param label what a long press does, for screen readers.
 * @param onSelect these are selected now, and nothing else.
 */
class GridSelection(
    val ids: Set<String>,
    val isActive: Boolean,
    val label: String,
    val onToggle: (id: String) -> Unit,
    val onSelect: (ids: Set<String>) -> Unit,
)

/** The long press itself is [selectByDragging]'s; here it is only for screen readers. */
@Composable
internal fun Modifier.openOrSelect(
    id: String,
    isSelected: Boolean,
    selection: GridSelection?,
    onOpen: (id: String) -> Unit,
): Modifier = when {
    selection == null -> clickable { onOpen(id) }
    selection.isActive -> toggleable(isSelected, role = Role.Checkbox) { selection.onToggle(id) }
    else -> semantics {
        onLongClick(selection.label) {
            selection.onToggle(id)
            true
        }
    }.clickable { onOpen(id) }
}

@Composable
internal fun SelectionMark(isSelected: Boolean, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Box(
        modifier
            .size(dimens.iconSize)
            .background(if (isSelected) colors.primary else colors.scrim, CircleShape)
            .border(dimens.borderWidth * 2, if (isSelected) colors.primary else colors.onSurface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                MagnestIcons.Check,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(dimens.iconSizeSmall),
            )
        }
    }
}

/** What is selected when the finger went from one image to another: everything between, and what was selected before. */
internal fun selectBetween(order: List<String>, from: String, to: String, before: Set<String>): Set<String> {
    val start = order.indexOf(from)
    val end = order.indexOf(to)
    if (start < 0 || end < 0) return before
    return before + order.subList(minOf(start, end), maxOf(start, end) + 1)
}

/** How near to the edge the finger makes the grid scroll along. */
private val ScrollEdge = 72.dp

/** How far it scrolls in a second with the finger right at the edge. */
private val ScrollSpeed = 900.dp

/** @param at where the finger is now. */
private data class Drag(val from: String, val before: Set<String>, val at: Offset)

/**
 * One gesture for the whole grid: it goes on over many images and while the grid scrolls. After the long press nothing below gets the
 * finger's movements any more, so neither a tap nor scrolling follows.
 *
 * @param overlap what lies behind the bottom bar: the grid's edge for the finger is above it.
 */
internal fun Modifier.selectByDragging(
    tiles: List<ImageTile>,
    state: LazyStaggeredGridState,
    selection: GridSelection,
    overlap: Dp,
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val startPadding = with(density) { MagnestTheme.dimens.spaceRegular.toPx() }
    val order by rememberUpdatedState(tiles.map { it.id })
    val currentSelection by rememberUpdatedState(selection)
    var drag by remember { mutableStateOf<Drag?>(null) }

    fun select(now: Drag) {
        val to = state.imageAt(now.at, startPadding) ?: return
        val ids = selectBetween(order, now.from, to, now.before)
        if (ids != currentSelection.ids || !currentSelection.isActive) currentSelection.onSelect(ids)
    }

    LaunchedEffect(drag != null, overlap) {
        if (drag == null) return@LaunchedEffect
        val covered = with(density) { overlap.toPx() }
        val edge = with(density) { ScrollEdge.toPx() }
        val speed = with(density) { ScrollSpeed.toPx() }
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val current = drag ?: break
            val pull = edgePull(current.at.y, state.layoutInfo.viewportSize.height - covered, edge)
            if (pull != 0f) {
                state.scrollBy(pull * speed * (now - last) / NANOS)
                select(current)
            }
            last = now
        }
    }

    pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!isLongPress(down)) return@awaitEachGesture
            val from = state.imageAt(down.position, startPadding) ?: return@awaitEachGesture
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val before = if (currentSelection.isActive) currentSelection.ids else emptySet()
            var now = Drag(from, before, down.position)
            try {
                drag = now
                select(now)
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.find { it.id == down.id }
                    event.changes.forEach(PointerInputChange::consume)
                    if (change != null && change.position != now.at) {
                        now = now.copy(at = change.position)
                        drag = now
                        select(now)
                    }
                } while (change != null && change.pressed)
            } finally {
                drag = null
            }
        }
    }
}

/** `false`: the finger left, moved on, or scrolls. */
private suspend fun AwaitPointerEventScope.isLongPress(down: PointerInputChange): Boolean =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        // The rest of the touch itself: the image below has taken it for a tap.
        awaitPointerEvent(PointerEventPass.Final)
        do {
            val event = awaitPointerEvent(PointerEventPass.Final)
            val isOver = event.changes.any {
                it.changedToUpIgnoreConsumed() || it.isConsumed || (it.position - down.position).getDistance() > viewConfiguration.touchSlop
            }
        } while (!isOver && event.changes.size == 1)
    } == null

/** From -1, up with full speed, to 1, down with full speed. */
internal fun edgePull(y: Float, height: Float, edge: Float): Float = when {
    height < edge * 2 -> 0f
    y < edge -> (y / edge - 1).coerceAtLeast(-1f)
    y > height - edge -> ((y - height) / edge + 1).coerceAtMost(1f)
    else -> 0f
}

/** The images' keys are their ids; header and footer have keys that are not in the order. */
private fun LazyStaggeredGridState.imageAt(finger: Offset, startPadding: Float): String? {
    // The items' places are counted from inside the grid's padding.
    val x = (finger.x - startPadding).toInt()
    val y = finger.y.toInt() - layoutInfo.beforeContentPadding
    return layoutInfo.visibleItemsInfo.find {
        it.contentType == IMAGE && x in it.offset.x until it.offset.x + it.size.width && y in it.offset.y until it.offset.y + it.size.height
    }?.key as? String
}

private const val NANOS = 1_000_000_000f
