package io.projectmagnest.library.ui.screen

import io.projectmagnest.libui.ui.compose.uikit.LocalBottomOverlap
import io.projectmagnest.libraryui.resources.library_failure_hidden
import io.projectmagnest.editing.compressingText
import io.projectmagnest.editing.compressSelectedMenuItem
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenuItem
import io.projectmagnest.libraryui.resources.library_trash
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import io.projectmagnest.libraryui.resources.library_menu
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenu
import io.projectmagnest.images.ui.GridSelection
import io.projectmagnest.editing.selectionStatusBar
import io.projectmagnest.editing.selectImagesMenuItem
import io.projectmagnest.editing.selectImageLabel
import io.projectmagnest.editing.SelectionOverlay
import io.projectmagnest.images.ui.GridReturn
import io.projectmagnest.libraryui.resources.library_add
import io.projectmagnest.libui.ui.compose.uikit.MagnestFloatingButton
import io.projectmagnest.libraryui.resources.library_uploads
import io.projectmagnest.libui.ui.compose.statusbar.StatusBarAction
import org.jetbrains.compose.resources.pluralStringResource
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.images.ui.ImageGridTexts
import io.projectmagnest.images.ui.ImageTile
import io.projectmagnest.images.ui.MagnestImageGrid
import io.projectmagnest.libraryui.resources.Res
import io.projectmagnest.libraryui.resources.library_empty_message
import io.projectmagnest.libraryui.resources.library_empty_title
import io.projectmagnest.libraryui.resources.library_failure_message
import io.projectmagnest.libraryui.resources.library_failure_title
import io.projectmagnest.libraryui.resources.library_load_more_failed
import io.projectmagnest.libraryui.resources.library_loading_more
import io.projectmagnest.libraryui.resources.library_not_allowed
import io.projectmagnest.libraryui.resources.library_refresh_failed
import io.projectmagnest.libraryui.resources.library_retry
import io.projectmagnest.libraryui.resources.library_title
import io.projectmagnest.libraryui.resources.library_untitled
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.BlockingAction
import io.projectmagnest.libui.ui.compose.uikit.MagnestBlockingMessageScreen
import io.projectmagnest.libui.ui.compose.uikit.MagnestEmptyMessage
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.compose.uikit.MagnestPullToRefresh
import io.projectmagnest.libui.ui.compose.uikit.SetAppSnackbar
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarData
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarStyle
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** @param onLeaving calls what it is given when the user goes to another screen. */
@Composable
fun LibraryScreen(
    onUploads: () -> Unit,
    onAddImages: (() -> Unit)?,
    onOpenImage: (id: String) -> Unit,
    onTrash: () -> Unit,
    gridReturn: GridReturn,
    onLeaving: @Composable (onLeft: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val title = stringResource(Res.string.library_title)
    val openUploads by viewModel.openUploads.collectAsStateWithLifecycle()
    val uploadsText = pluralStringResource(Res.plurals.library_uploads, openUploads, openUploads)
    val currentOnUploads by rememberUpdatedState(onUploads)
    val selection by viewModel.selection.state.collectAsStateWithLifecycle()
    onLeaving(viewModel.selection::onEnded)
    SelectionOverlay(selection, viewModel.selection)
    val more = stringResource(Res.string.library_menu)
    var isMenuOpen by remember { mutableStateOf(false) }
    val running by viewModel.compressing.collectAsStateWithLifecycle()
    val compressing = compressingText(running)
    val ownBar = remember(title, openUploads, uploadsText, more, compressing) {
        val mark = StatusBarAction(MagnestIcons.ArrowUp, uploadsText, label = "$openUploads") { currentOnUploads() }
        val menu = StatusBarAction(MagnestIcons.More, more) { isMenuOpen = true }
        AppStatusBarConfig(title, compressing, actions = if (openUploads > 0) listOf(mark, menu) else listOf(menu))
    }
    SetAppStatusBar(selectionStatusBar(selection, viewModel.selection, isInCollection = false) { isMenuOpen = true } ?: ownBar)
    val hasRefreshFailed = (uiState as? LibraryUxState.Content)?.hasRefreshFailed == true
    SetAppSnackbar(
        data = if (hasRefreshFailed) refreshFailedNotice() else null,
        onRetry = viewModel::onRetry,
        onClose = viewModel::onNoticeDismissed,
        onDismiss = viewModel::onNoticeDismissed,
    )

    val currentOnOpenImage by rememberUpdatedState(onOpenImage)
    val open: (String) -> Unit = remember(viewModel) {
        {
            viewModel.onOpen()
            currentOnOpenImage(it)
        }
    }
    Box(modifier.fillMaxSize()) {
        val gridSelection = GridSelection(
            selection.ids,
            selection.isActive,
            selectImageLabel(),
            viewModel.selection::onToggled,
            viewModel.selection::onSelected,
        )
        LibraryContent(uiState, viewModel::onRefresh, viewModel::onRetry, viewModel::onLastVisibleIndex, open, gridReturn, gridSelection)
        // Also without a connection: the images wait in the upload queue.
        if (onAddImages != null && uiState != LibraryUxState.Loading && !selection.isActive) {
            MagnestFloatingButton(
                icon = MagnestIcons.Plus,
                contentDescription = stringResource(Res.string.library_add),
                onClick = onAddImages,
                modifier = Modifier.align(Alignment.BottomEnd).padding(MagnestTheme.dimens.screenEdge),
            )
        }
        Box(Modifier.align(Alignment.TopEnd).padding(end = MagnestTheme.dimens.spaceSmall)) {
            MagnestMenu(
                isOpen = isMenuOpen,
                items = if (selection.isActive) {
                    listOf(compressSelectedMenuItem(selection, viewModel.selection))
                } else {
                    listOf(
                        selectImagesMenuItem(isEnabled = uiState is LibraryUxState.Content, viewModel.selection::onStarted),
                        MagnestMenuItem(stringResource(Res.string.library_trash), MagnestIcons.Trash, onClick = onTrash),
                    )
                },
                onDismiss = { isMenuOpen = false },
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
    onOpen: (id: String) -> Unit,
    gridReturn: GridReturn,
    selection: GridSelection? = null,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        LibraryUxState.Loading -> Box(
            modifier.fillMaxSize().padding(bottom = LocalBottomOverlap.current),
            contentAlignment = Alignment.Center,
        ) {
            MagnestLoader(color = MagnestTheme.colors.primary)
        }
        is LibraryUxState.Failure -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.library_failure_title),
            message = stringResource(
                when {
                    !uiState.isAllowed -> Res.string.library_not_allowed
                    uiState.isWaitingForHidden -> Res.string.library_failure_hidden
                    else -> Res.string.library_failure_message
                },
            ),
            actions = listOf(BlockingAction(stringResource(Res.string.library_retry), onRetry, icon = MagnestIcons.Refresh)),
            modifier = modifier,
        )
        is LibraryUxState.Empty -> MagnestPullToRefresh(uiState.isRefreshing, onRefresh, modifier.fillMaxSize()) {
            MagnestEmptyMessage(stringResource(Res.string.library_empty_title), stringResource(Res.string.library_empty_message))
        }
        is LibraryUxState.Content -> MagnestPullToRefresh(uiState.isRefreshing, onRefresh, modifier.fillMaxSize()) {
            LibraryGrid(uiState, onRetry, onLastVisibleIndex, onOpen, gridReturn, selection)
        }
    }
}

@Composable
private fun LibraryGrid(
    content: LibraryUxState.Content,
    onRetry: () -> Unit,
    onLastVisibleIndex: (Int) -> Unit,
    onOpen: (id: String) -> Unit,
    gridReturn: GridReturn,
    selection: GridSelection?,
) = MagnestImageGrid(
    tiles = content.tiles,
    paging = content.paging,
    contactTimes = content.contactTimes,
    texts = ImageGridTexts(
        untitled = stringResource(Res.string.library_untitled),
        loadingMore = stringResource(Res.string.library_loading_more),
        loadMoreFailed = stringResource(Res.string.library_load_more_failed),
        retry = stringResource(Res.string.library_retry),
    ),
    onRetry = onRetry,
    onLastVisibleIndex = onLastVisibleIndex,
    onOpen = onOpen,
    gridReturn = gridReturn,
    selection = selection,
)

@Composable
private fun refreshFailedNotice() = TopSnackbarData(
    title = stringResource(Res.string.library_refresh_failed),
    style = TopSnackbarStyle.Warning,
    icon = MagnestIcons.AlertTriangle,
    showRetry = true,
    showClose = true,
)

private val PreviewTiles = listOf(0.8f, 0.6f, 1f, 0.77f, 0.71f, 1.25f, 2f, 0.5f).mapIndexed { index, ratio ->
    ImageTile("$index", previewUrl = null, aspectRatio = ratio, animatedFormat = "GIF".takeIf { index == 2 })
}

@ReferenceDevicePreview
@Composable
private fun LibraryContentPreview() = MagnestTheme { LibraryContent(LibraryUxState.Content(PreviewTiles), {}, {}, {}, {}, GridReturn()) }

@ReferenceDevicePreview
@Composable
private fun LibraryEmptyPreview() = MagnestTheme { LibraryContent(LibraryUxState.Empty(), {}, {}, {}, {}, GridReturn()) }

@ReferenceDevicePreview
@Composable
private fun LibraryWaitingPreview() =
    MagnestTheme { LibraryContent(LibraryUxState.Failure(isWaitingForHidden = true), {}, {}, {}, {}, GridReturn()) }

@ReferenceDevicePreview
@Composable
private fun LibraryFailurePreview() = MagnestTheme { LibraryContent(LibraryUxState.Failure(), {}, {}, {}, {}, GridReturn()) }
