package io.projectmagnest.library.ui.screen

import io.projectmagnest.libraryui.resources.library_add
import io.projectmagnest.libui.ui.compose.uikit.MagnestFloatingButton
import io.projectmagnest.libraryui.resources.library_uploads
import io.projectmagnest.libui.ui.compose.statusbar.StatusBarAction
import org.jetbrains.compose.resources.pluralStringResource
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.images.ui.MagnestRemoteImage
import io.projectmagnest.libraryui.resources.Res
import io.projectmagnest.libraryui.resources.library_empty_message
import io.projectmagnest.libraryui.resources.library_empty_title
import io.projectmagnest.libraryui.resources.library_failure_message
import io.projectmagnest.libraryui.resources.library_failure_title
import io.projectmagnest.libraryui.resources.library_load_more_failed
import io.projectmagnest.libraryui.resources.library_loading_more
import io.projectmagnest.libraryui.resources.library_refresh_failed
import io.projectmagnest.libraryui.resources.library_retry
import io.projectmagnest.libraryui.resources.library_title
import io.projectmagnest.libraryui.resources.library_untitled
import io.projectmagnest.libui.ui.compose.paging.PagingScrollTrigger
import io.projectmagnest.libui.ui.compose.paging.pagingFooter
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.BlockingAction
import io.projectmagnest.libui.ui.compose.uikit.MagnestBlockingMessageScreen
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.compose.uikit.MagnestPullToRefresh
import io.projectmagnest.libui.ui.compose.uikit.SetAppSnackbar
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarData
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarStyle
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** The narrowest column when there are more than two, from the web app's grid. */
private val MinColumnWidth = 200.dp

@Composable
fun LibraryScreen(
    onUploads: () -> Unit,
    onAddImages: (() -> Unit)?,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val title = stringResource(Res.string.library_title)
    val openUploads by viewModel.openUploads.collectAsStateWithLifecycle()
    val uploadsText = pluralStringResource(Res.plurals.library_uploads, openUploads, openUploads)
    val currentOnUploads by rememberUpdatedState(onUploads)
    SetAppStatusBar(
        remember(title, openUploads, uploadsText) {
            val mark = StatusBarAction(MagnestIcons.ArrowUp, uploadsText, label = "$openUploads") { currentOnUploads() }
            AppStatusBarConfig(title, actions = if (openUploads > 0) listOf(mark) else emptyList())
        },
    )
    val hasRefreshFailed = (uiState as? LibraryUxState.Content)?.hasRefreshFailed == true
    SetAppSnackbar(
        data = if (hasRefreshFailed) refreshFailedNotice() else null,
        onRetry = viewModel::onRetry,
        onClose = viewModel::onNoticeDismissed,
        onDismiss = viewModel::onNoticeDismissed,
    )

    Box(modifier.fillMaxSize()) {
        LibraryContent(uiState, viewModel::onRefresh, viewModel::onRetry, viewModel::onLastVisibleIndex)
        // Also without a connection: the images wait in the upload queue.
        if (onAddImages != null && uiState != LibraryUxState.Loading) {
            MagnestFloatingButton(
                icon = MagnestIcons.Plus,
                contentDescription = stringResource(Res.string.library_add),
                onClick = onAddImages,
                modifier = Modifier.align(Alignment.BottomEnd).padding(MagnestTheme.dimens.screenEdge),
            )
        }
    }
}

@Composable
private fun LibraryContent(
    uiState: LibraryUxState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLastVisibleIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        LibraryUxState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MagnestLoader(color = MagnestTheme.colors.primary)
        }
        LibraryUxState.Failure -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.library_failure_title),
            message = stringResource(Res.string.library_failure_message),
            actions = listOf(BlockingAction(stringResource(Res.string.library_retry), onRetry, icon = MagnestIcons.Refresh)),
            modifier = modifier,
        )
        is LibraryUxState.Empty -> MagnestPullToRefresh(uiState.isRefreshing, onRefresh, modifier.fillMaxSize()) { EmptyLibrary() }
        is LibraryUxState.Content -> MagnestPullToRefresh(uiState.isRefreshing, onRefresh, modifier.fillMaxSize()) {
            LibraryGrid(uiState, onRetry, onLastVisibleIndex)
        }
    }
}

@Composable
private fun LibraryGrid(content: LibraryUxState.Content, onRetry: () -> Unit, onLastVisibleIndex: (Int) -> Unit) {
    val dimens = MagnestTheme.dimens
    val gridState = rememberLazyStaggeredGridState()
    val loadingText = stringResource(Res.string.library_loading_more)
    val errorText = stringResource(Res.string.library_load_more_failed)
    val retryText = stringResource(Res.string.library_retry)
    // The grid holds on to the image it shows first. At the top that would hide what is new above it.
    Snapshot.withoutReadObservation {
        if (gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0) gridState.requestScrollToItem(0)
    }
    // Each image goes into the column that is shorter so far: that is what this grid does by itself.
    LazyVerticalStaggeredGrid(
        columns = LibraryColumns(MinColumnWidth),
        state = gridState,
        contentPadding = PaddingValues(
            start = dimens.spaceRegular,
            top = dimens.spaceRegular,
            end = dimens.spaceRegular,
            // The "+" never covers the last image for good.
            bottom = dimens.floatingButton + dimens.screenEdge * 2,
        ),
        verticalItemSpacing = dimens.spaceRegular,
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(content.tiles, key = { it.id }, contentType = { "image" }) { Tile(it, content.contactTimes) }
        pagingFooter(content.paging, loadingText, errorText, retryText, onRetry)
    }
    PagingScrollTrigger(gridState, onLastVisibleIndex)
}

/** Its place is known before the preview arrives, so nothing jumps. */
@Composable
private fun Tile(tile: LibraryTile, contactTimes: Int) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    Box(Modifier.fillMaxWidth().aspectRatio(tile.aspectRatio).clip(RoundedCornerShape(dimens.radiusImage))) {
        MagnestRemoteImage(
            url = tile.previewUrl,
            contentDescription = tile.title ?: stringResource(Res.string.library_untitled),
            modifier = Modifier.fillMaxSize(),
            retryKey = contactTimes,
            placeholder = { Box(Modifier.fillMaxSize().background(colors.surfaceVariant)) },
        )
        if (tile.animatedFormat != null) {
            Text(
                text = tile.animatedFormat,
                style = MagnestTheme.typography.labelSmall,
                color = colors.onSurface,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(dimens.spaceSmall)
                    .background(colors.scrim, RoundedCornerShape(dimens.radiusSmall))
                    .padding(horizontal = dimens.spaceSmall, vertical = dimens.spaceTiny),
            )
        }
    }
}

@Composable
private fun EmptyLibrary() {
    val dimens = MagnestTheme.dimens
    Column(
        modifier = Modifier
            .fillMaxSize()
            // It must scroll, or it could not be pulled down.
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.spaceXLarge, vertical = dimens.spaceXXLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall, Alignment.CenterVertically),
    ) {
        Text(
            text = stringResource(Res.string.library_empty_title),
            style = MagnestTheme.typography.headlineSmall,
            color = MagnestTheme.colors.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.library_empty_message),
            style = MagnestTheme.typography.bodyMedium,
            color = MagnestTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun refreshFailedNotice() = TopSnackbarData(
    title = stringResource(Res.string.library_refresh_failed),
    style = TopSnackbarStyle.Warning,
    icon = MagnestIcons.AlertTriangle,
    showRetry = true,
    showClose = true,
)

private val PreviewTiles = listOf(0.8f, 0.6f, 1f, 0.77f, 0.71f, 1.25f, 2f, 0.5f).mapIndexed { index, ratio ->
    LibraryTile("$index", previewUrl = null, aspectRatio = ratio, animatedFormat = "GIF".takeIf { index == 2 })
}

@ReferenceDevicePreview
@Composable
private fun LibraryContentPreview() = MagnestTheme { LibraryContent(LibraryUxState.Content(PreviewTiles), {}, {}, {}) }

@ReferenceDevicePreview
@Composable
private fun LibraryEmptyPreview() = MagnestTheme { LibraryContent(LibraryUxState.Empty(), {}, {}, {}) }

@ReferenceDevicePreview
@Composable
private fun LibraryFailurePreview() = MagnestTheme { LibraryContent(LibraryUxState.Failure, {}, {}, {}) }
