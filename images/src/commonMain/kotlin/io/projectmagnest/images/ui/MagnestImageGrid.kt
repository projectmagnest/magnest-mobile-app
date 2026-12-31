package io.projectmagnest.images.ui

import io.projectmagnest.libui.ui.compose.uikit.LocalBottomOverlap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.border
import io.projectmagnest.libui.nav.NavResultKey
import io.projectmagnest.libui.nav.ConsumeNavResult
import androidx.navigation.NavBackStackEntry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.projectmagnest.content.ServerImage
import io.projectmagnest.libcommon.paging.PagingState
import io.projectmagnest.libui.ui.compose.paging.PagingScrollTrigger
import io.projectmagnest.libui.ui.compose.paging.pagingFooter
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** What an image is among the things in the grid. */
internal const val IMAGE = "image"

/** The narrowest column when there are more than two, from the web app's grid. */
private val MinColumnWidth = 200.dp

/** @param aspectRatio width by height, already limited to what the grid shows, see [gridRatio]. */
data class ImageTile(
    val id: String,
    val previewUrl: String?,
    val aspectRatio: Float,
    val title: String? = null,
    val animatedFormat: String? = null,
)

/** @param isUrgent stands out. */
data class TileNote(val text: String, val isUrgent: Boolean = false)

fun ServerImage.toTile(previewUrl: String?) = ImageTile(id, previewUrl, gridRatio(width, height), title, animatedFormat)

/**
 * The image the user saw last in the item view. The item view writes it for the screen below, which reads it with
 * [rememberReturn]. The key lies here because the grid is what reads it, on every screen that has one.
 */
val LastSeenImage = NavResultKey<String>("last-seen-image")

/** Where to return to in a grid. @param imageId `null` once the grid is there. */
@Stable
class GridReturn internal constructor(private val wanted: MutableState<String?>) {
    /** Nowhere: for previews. */
    constructor() : this(mutableStateOf(null))

    val imageId: String? get() = wanted.value
    fun onDone() {
        wanted.value = null
    }
}

@Composable
fun NavBackStackEntry.rememberReturn(): GridReturn {
    val wanted = rememberSaveable { mutableStateOf<String?>(null) }
    ConsumeNavResult(LastSeenImage) { wanted.value = it }
    return remember { GridReturn(wanted) }
}

/**
 * One thing above the images that scrolls with them. Many small ones instead of a tall one: only what is on screen is drawn.
 *
 * @param key unlike the id of any image.
 * @param isWide across all columns; otherwise in one column, like an image.
 */
class GridPart(val key: String, val contentType: String = key, val isWide: Boolean = true, val content: @Composable () -> Unit)

/** The feature's own words. @param untitled is read out for an image without a title. */
data class ImageGridTexts(val untitled: String, val loadingMore: String, val loadMoreFailed: String, val retry: String)

/**
 * The one grid for browsing images: in the library, in a collection and in Unsorted (MOB-LIB-2). Columns of equal width, images in their own
 * proportions, each new one in the column that is shorter so far.
 *
 * @param paging for the footer only.
 * @param above what comes before the images, for the number of columns that fit.
 * @param onOpen a tap on an image.
 * @param gridReturn the user comes back from the item view: the image they saw last is brought into view, loaded first if needed.
 * @param contactTimes changes when the server is reached again: previews that are missing are tried once more.
 * @param note a few words on each image.
 * @param selection `null`: images can only be opened.
 */
@Composable
fun MagnestImageGrid(
    tiles: List<ImageTile>,
    paging: PagingState<*, *>,
    contactTimes: Int,
    texts: ImageGridTexts,
    onRetry: () -> Unit,
    onLastVisibleIndex: (Int) -> Unit,
    onOpen: (id: String) -> Unit,
    gridReturn: GridReturn,
    modifier: Modifier = Modifier,
    state: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    above: (columns: Int) -> List<GridPart> = { emptyList() },
    selection: GridSelection? = null,
    note: (@Composable (id: String) -> TileNote?)? = null,
) {
    val dimens = MagnestTheme.dimens
    var columns by rememberSaveable { mutableIntStateOf(MIN_COLUMNS) }
    val parts = above(columns)
    val overlap = LocalBottomOverlap.current
    // The grid holds on to the image it shows first. At the top that would hide what is new above it.
    // Before it was measured it holds on to nothing, and a request then loses a header in a grid that the user comes back to.
    Snapshot.withoutReadObservation {
        val isAtTop = state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0
        if (isAtTop && state.layoutInfo.totalItemsCount > 0) state.requestScrollToItem(0)
    }
    // Each image goes into the column that is shorter so far: that is what this grid does by itself.
    LazyVerticalStaggeredGrid(
        columns = ImageColumns(MinColumnWidth) { columns = it },
        state = state,
        contentPadding = PaddingValues(
            start = dimens.spaceRegular,
            top = dimens.spaceRegular,
            end = dimens.spaceRegular,
            // The "+" never covers the last image for good.
            bottom = dimens.floatingButton + dimens.screenEdge * 2 + overlap,
        ),
        verticalItemSpacing = dimens.spaceRegular,
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
        modifier = modifier.fillMaxSize().then(
            if (selection ==
                null
            ) {
                Modifier
            } else {
                Modifier.selectByDragging(tiles, state, selection, overlap)
            },
        ),
    ) {
        parts.forEach { part ->
            val span = if (part.isWide) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane
            item(key = part.key, contentType = part.contentType, span = span) { part.content() }
        }
        items(tiles, key = {
            it.id
        }, contentType = { IMAGE }) { Tile(it, contactTimes, texts.untitled, onOpen, selection, note?.invoke(it.id)) }
        pagingFooter(paging, texts.loadingMore, texts.loadMoreFailed, texts.retry, onRetry)
    }
    val partsNow by rememberUpdatedState(parts.size)
    // Only images count: many parts above them must not load page after page.
    PagingScrollTrigger(state) { onLastVisibleIndex((it - partsNow).coerceAtLeast(0)) }
    ReturnTo(gridReturn, tiles, paging, state, rowsAbove = parts.size, onLastVisibleIndex)
}

@Composable
private fun ReturnTo(
    gridReturn: GridReturn,
    tiles: List<ImageTile>,
    paging: PagingState<*, *>,
    state: LazyStaggeredGridState,
    rowsAbove: Int,
    onLastVisibleIndex: (Int) -> Unit,
) {
    val wanted = gridReturn.imageId ?: return
    val covered = with(LocalDensity.current) { LocalBottomOverlap.current.roundToPx() }
    LaunchedEffect(wanted, tiles.size, paging) {
        val index = tiles.indexOfFirst { it.id == wanted }
        when {
            index >= 0 -> {
                if (!state.showsWhole(index + rowsAbove, covered)) state.scrollToItem(index + rowsAbove)
                gridReturn.onDone()
            }
            // The user swiped further than the grid was loaded.
            !paging.endReached && paging.appendFailure == null && paging.refreshFailure == null -> onLastVisibleIndex(tiles.lastIndex)
            else -> gridReturn.onDone()
        }
    }
}

/** @param covered what lies behind the bottom bar. */
private fun LazyStaggeredGridState.showsWhole(index: Int, covered: Int): Boolean {
    val item = layoutInfo.visibleItemsInfo.find { it.index == index } ?: return false
    return item.offset.y >= layoutInfo.viewportStartOffset && item.offset.y + item.size.height <= layoutInfo.viewportEndOffset - covered
}

/** Its place is known before the preview arrives, so nothing jumps. */
@Composable
private fun Tile(
    tile: ImageTile,
    contactTimes: Int,
    untitled: String,
    onOpen: (id: String) -> Unit,
    selection: GridSelection?,
    note: TileNote?,
) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val shape = RoundedCornerShape(dimens.radiusImage)
    val isSelected = selection?.isActive == true && tile.id in selection.ids
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(tile.aspectRatio)
            .clip(shape)
            .then(Modifier.openOrSelect(tile.id, isSelected, selection, onOpen))
            .then(if (isSelected) Modifier.border(dimens.borderWidth * 2, colors.primary, shape) else Modifier),
    ) {
        MagnestRemoteImage(
            url = tile.previewUrl,
            contentDescription = tile.title ?: untitled,
            modifier = Modifier.fillMaxSize(),
            retryKey = contactTimes,
            placeholder = { Box(Modifier.fillMaxSize().background(colors.surfaceVariant)) },
        )
        if (selection?.isActive == true) SelectionMark(isSelected, Modifier.align(Alignment.TopStart).padding(dimens.spaceSmall))
        Column(
            Modifier.align(Alignment.BottomStart).padding(dimens.spaceSmall),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceTiny),
        ) {
            if (tile.animatedFormat != null) TileMark(tile.animatedFormat, colors.onSurface, colors.scrim)
            if (note != null) {
                TileMark(
                    note.text,
                    if (note.isUrgent) colors.onError else colors.onSurface,
                    if (note.isUrgent) colors.error else colors.scrim,
                )
            }
        }
    }
}

@Composable
private fun TileMark(text: String, color: Color, background: Color) {
    val dimens = MagnestTheme.dimens
    Text(
        text = text,
        style = MagnestTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .background(background, RoundedCornerShape(dimens.radiusSmall))
            .padding(horizontal = dimens.spaceSmall, vertical = dimens.spaceTiny),
    )
}

/** The image's own proportions. Only extremely tall or wide ones are cropped, to 1:2 and 2:1 (MOB-LIB-2). */
fun gridRatio(width: Int, height: Int): Float =
    if (width <= 0 || height <= 0) 1f else (width.toFloat() / height).coerceIn(TALLEST, WIDEST)

private const val TALLEST = 0.5f
private const val WIDEST = 2f

@ReferenceDevicePreview
@Composable
private fun MagnestImageGridPreview() = MagnestTheme {
    val tiles = listOf(0.8f, 0.6f, 1f, 0.77f, 0.71f, 1.25f, 2f, 0.5f).mapIndexed { index, ratio ->
        ImageTile("$index", previewUrl = null, aspectRatio = ratio, animatedFormat = "GIF".takeIf { index == 2 })
    }
    val selection = GridSelection(setOf("0", "2"), isActive = true, label = "", onToggle = {}, onSelect = {})
    MagnestImageGrid(tiles, PagingState<Nothing, Nothing>(), 0, ImageGridTexts("", "", "", ""), {
    }, {}, {}, GridReturn(), selection = selection)
}
