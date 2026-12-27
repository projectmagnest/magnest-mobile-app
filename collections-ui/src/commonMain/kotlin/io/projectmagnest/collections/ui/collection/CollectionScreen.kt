package io.projectmagnest.collections.ui.collection

import io.projectmagnest.editing.compressSelectedMenuItem
import io.projectmagnest.images.ui.GridSelection
import io.projectmagnest.editing.selectionStatusBar
import io.projectmagnest.editing.selectImagesMenuItem
import io.projectmagnest.editing.selectImageLabel
import io.projectmagnest.editing.SelectionOverlay
import io.projectmagnest.collectionsui.resources.collections_menu_offline
import io.projectmagnest.collectionsui.resources.collections_menu_trash
import io.projectmagnest.collectionsui.resources.collections_menu_edit
import io.projectmagnest.collectionsui.resources.collections_menu
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenuItem
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenu
import io.projectmagnest.libui.ui.compose.statusbar.StatusBarAction
import io.projectmagnest.collections.ui.form.CollectionFormSheet
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import io.projectmagnest.images.ui.GridReturn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import io.projectmagnest.collectionsui.resources.Res
import io.projectmagnest.collectionsui.resources.collections_add
import io.projectmagnest.collectionsui.resources.collections_collection_empty_message
import io.projectmagnest.collectionsui.resources.collections_collection_empty_title
import io.projectmagnest.collectionsui.resources.collections_gone_action
import io.projectmagnest.collectionsui.resources.collections_gone_message
import io.projectmagnest.collectionsui.resources.collections_gone_title
import io.projectmagnest.collectionsui.resources.collections_image_count
import io.projectmagnest.collectionsui.resources.collections_images_failure_message
import io.projectmagnest.collectionsui.resources.collections_images_failure_title
import io.projectmagnest.collectionsui.resources.collections_images_load_more_failed
import io.projectmagnest.collectionsui.resources.collections_images_refresh_failed
import io.projectmagnest.collectionsui.resources.collections_loading_more
import io.projectmagnest.collectionsui.resources.collections_not_allowed
import io.projectmagnest.collectionsui.resources.collections_retry
import io.projectmagnest.collectionsui.resources.collections_unsorted
import io.projectmagnest.collectionsui.resources.collections_unsorted_empty_message
import io.projectmagnest.collectionsui.resources.collections_unsorted_empty_title
import io.projectmagnest.collectionsui.resources.collections_untitled
import io.projectmagnest.images.ui.ImageGridTexts
import io.projectmagnest.images.ui.ImageTile
import io.projectmagnest.images.ui.MagnestImageGrid
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.BlockingAction
import io.projectmagnest.libui.ui.compose.uikit.MagnestBlockingMessageScreen
import io.projectmagnest.libui.ui.compose.uikit.MagnestEmptyMessage
import io.projectmagnest.libui.ui.compose.uikit.MagnestFloatingButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.compose.uikit.MagnestPullToRefresh
import io.projectmagnest.libui.ui.compose.uikit.SetAppSnackbar
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarData
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarStyle
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * MOB-LIB-6: the images of one collection, or Unsorted.
 *
 * @param onLeaving calls what it is given when the user goes to another screen.
 * @param rememberAddImages "+" with this place chosen, from the collection's id and name; `null` where it does not exist yet.
 */
@Composable
fun CollectionScreen(
    onBack: () -> Unit,
    rememberAddImages: @Composable (id: String?, name: String?) -> (() -> Unit)?,
    onOpenImage: (id: String) -> Unit,
    gridReturn: GridReturn,
    onLeaving: @Composable (onLeft: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CollectionViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val header = uiState.header
    val body = uiState.body

    val title = if (uiState.id == null) stringResource(Res.string.collections_unsorted) else header?.name.orEmpty()
    val currentOnBack by rememberUpdatedState(onBack)
    val more = stringResource(Res.string.collections_menu)
    var isMenuOpen by remember { mutableStateOf(false) }
    val hasMenu = uiState.menu != null
    val selection by viewModel.selection.state.collectAsStateWithLifecycle()
    onLeaving(viewModel.selection::onEnded)
    SelectionOverlay(selection, viewModel.selection)
    val ownBar = remember(title, more, hasMenu) {
        val menu = StatusBarAction(MagnestIcons.More, more) { isMenuOpen = true }
        AppStatusBarConfig(title, onBack = { currentOnBack() }, actions = if (hasMenu) listOf(menu) else emptyList())
    }
    SetAppStatusBar(selectionStatusBar(selection, viewModel.selection, isInCollection = uiState.id != null) { isMenuOpen = true } ?: ownBar)
    LaunchedEffect(uiState.isTrashed) { if (uiState.isTrashed) currentOnBack() }
    SetAppSnackbar(
        data = if ((body as? CollectionBody.Content)?.hasRefreshFailed == true) refreshFailedNotice() else null,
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
        CollectionContent(
            uiState,
            viewModel::onRefresh,
            viewModel::onRetry,
            viewModel::onLastVisibleIndex,
            onBack,
            open,
            gridReturn,
            gridSelection,
        )
        val onAddImages = rememberAddImages(uiState.id, header?.name)
        // The sheet needs the name. Also without a connection: the images wait in the upload queue.
        if (onAddImages != null && !selection.isActive && body != CollectionBody.Gone && (uiState.id == null || header != null)) {
            MagnestFloatingButton(
                icon = MagnestIcons.Plus,
                contentDescription = stringResource(Res.string.collections_add),
                onClick = onAddImages,
                modifier = Modifier.align(Alignment.BottomEnd).padding(MagnestTheme.dimens.screenEdge),
            )
        }
        uiState.menu?.let { menu ->
            Box(Modifier.align(Alignment.TopEnd).padding(end = MagnestTheme.dimens.spaceSmall)) {
                if (selection.isActive) {
                    val items = listOf(compressSelectedMenuItem(selection, viewModel.selection))
                    MagnestMenu(isMenuOpen, items, onDismiss = { isMenuOpen = false })
                } else {
                    Menu(menu, isMenuOpen, viewModel::onEdit, viewModel.selection::onStarted, viewModel::onMoveToTrash) {
                        isMenuOpen = false
                    }
                }
            }
        }
    }
    uiState.form?.let { CollectionFormSheet(it, viewModel) }
}

@Composable
private fun Menu(
    menu: CollectionMenu,
    isOpen: Boolean,
    onEdit: () -> Unit,
    onSelect: () -> Unit,
    onTrash: () -> Unit,
    onDismiss: () -> Unit,
) = MagnestMenu(
    isOpen = isOpen,
    items = listOfNotNull(
        MagnestMenuItem(stringResource(Res.string.collections_menu_edit), MagnestIcons.Edit, isEnabled = menu.canChange, onClick = onEdit)
            .takeIf { menu.isCollection },
        selectImagesMenuItem(menu.canSelect, onSelect),
        MagnestMenuItem(
            stringResource(Res.string.collections_menu_trash),
            MagnestIcons.Trash,
            isDestructive = true,
            isEnabled = menu.canChange,
            onClick = onTrash,
        ).takeIf { menu.isCollection },
    ),
    onDismiss = onDismiss,
    note = if (menu.canChange || !menu.isCollection) null else stringResource(Res.string.collections_menu_offline),
)

@Composable
private fun CollectionContent(
    uiState: CollectionUxState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLastVisibleIndex: (Int) -> Unit,
    onBack: () -> Unit,
    onOpen: (id: String) -> Unit,
    gridReturn: GridReturn,
    selection: GridSelection? = null,
) {
    val header = uiState.header
    when (val body = uiState.body) {
        CollectionBody.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MagnestLoader(color = MagnestTheme.colors.primary)
        }
        is CollectionBody.Failure -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.collections_images_failure_title),
            message = stringResource(
                if (body.isAllowed) Res.string.collections_images_failure_message else Res.string.collections_not_allowed,
            ),
            actions = listOf(BlockingAction(stringResource(Res.string.collections_retry), onRetry, icon = MagnestIcons.Refresh)),
        )
        CollectionBody.Gone -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.collections_gone_title),
            message = stringResource(Res.string.collections_gone_message),
            actions = listOf(BlockingAction(stringResource(Res.string.collections_gone_action), onBack)),
        )
        is CollectionBody.Empty -> MagnestPullToRefresh(body.isRefreshing, onRefresh, Modifier.fillMaxSize()) {
            Column {
                if (header?.description != null) {
                    HeaderText(
                        header,
                        Modifier.padding(horizontal = MagnestTheme.dimens.spaceRegular).padding(top = MagnestTheme.dimens.spaceRegular),
                    )
                }
                EmptyMessage(isUnsorted = uiState.id == null)
            }
        }
        is CollectionBody.Content -> MagnestPullToRefresh(body.isRefreshing, onRefresh, Modifier.fillMaxSize()) {
            MagnestImageGrid(
                tiles = body.tiles,
                paging = body.paging,
                contactTimes = body.contactTimes,
                texts = ImageGridTexts(
                    untitled = stringResource(Res.string.collections_untitled),
                    loadingMore = stringResource(Res.string.collections_loading_more),
                    loadMoreFailed = stringResource(Res.string.collections_images_load_more_failed),
                    retry = stringResource(Res.string.collections_retry),
                ),
                onRetry = onRetry,
                onLastVisibleIndex = onLastVisibleIndex,
                onOpen = onOpen,
                gridReturn = gridReturn,
                header = header?.let { { HeaderText(it) } },
                selection = selection,
            )
        }
    }
}

/** "48 images · Peaks, ridges and the light on them." */
@Composable
private fun HeaderText(header: CollectionHeader, modifier: Modifier = Modifier) {
    val count = pluralStringResource(Res.plurals.collections_image_count, header.imageCount, header.imageCount)
    Text(
        text = listOfNotNull(count, header.description).joinToString(" · "),
        style = MagnestTheme.typography.bodyMedium,
        color = MagnestTheme.colors.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun EmptyMessage(isUnsorted: Boolean) = if (isUnsorted) {
    MagnestEmptyMessage(
        stringResource(Res.string.collections_unsorted_empty_title),
        stringResource(Res.string.collections_unsorted_empty_message),
    )
} else {
    MagnestEmptyMessage(
        stringResource(Res.string.collections_collection_empty_title),
        stringResource(Res.string.collections_collection_empty_message),
    )
}

@Composable
private fun refreshFailedNotice() = TopSnackbarData(
    title = stringResource(Res.string.collections_images_refresh_failed),
    style = TopSnackbarStyle.Warning,
    icon = MagnestIcons.AlertTriangle,
    showRetry = true,
    showClose = true,
)

@Composable
private fun PreviewOf(body: CollectionBody) = MagnestTheme {
    val header = CollectionHeader("Mountains", 48, "Peaks, ridges and the light on them.")
    CollectionContent(CollectionUxState("a", header, body), {}, {}, {}, {}, {}, GridReturn())
}

@ReferenceDevicePreview
@Composable
private fun CollectionPreview() = PreviewOf(
    CollectionBody.Content(listOf(0.8f, 0.6f, 1f, 0.77f, 0.71f, 1.25f).mapIndexed { index, ratio -> ImageTile("$index", null, ratio) }),
)

@ReferenceDevicePreview
@Composable
private fun CollectionEmptyPreview() = PreviewOf(CollectionBody.Empty())

@ReferenceDevicePreview
@Composable
private fun CollectionGonePreview() = PreviewOf(CollectionBody.Gone)
