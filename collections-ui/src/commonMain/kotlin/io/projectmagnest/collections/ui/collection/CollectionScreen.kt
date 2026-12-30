package io.projectmagnest.collections.ui.collection

import io.projectmagnest.libui.ui.compose.uikit.LocalBottomOverlap
import io.projectmagnest.collectionsui.resources.collections_hidden_show
import io.projectmagnest.collectionsui.resources.collections_hidden_notice
import io.projectmagnest.collectionsui.resources.collections_menu_hide
import io.projectmagnest.collectionsui.resources.collections_menu_show
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonSize
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestTag
import io.projectmagnest.editing.hiddenTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import io.projectmagnest.content.NamedSection
import io.projectmagnest.editing.compressSelectedMenuItem
import io.projectmagnest.images.ui.GridSelection
import io.projectmagnest.editing.selectionStatusBar
import io.projectmagnest.editing.takeOutSelectedMenuItem
import io.projectmagnest.editing.selectImagesMenuItem
import io.projectmagnest.editing.selectImageLabel
import io.projectmagnest.editing.SectionChooserSheet
import io.projectmagnest.editing.SelectionOverlay
import io.projectmagnest.collectionsui.resources.collections_menu_offline
import io.projectmagnest.collectionsui.resources.collections_menu_trash
import io.projectmagnest.collectionsui.resources.collections_menu_edit
import io.projectmagnest.collectionsui.resources.collections_menu
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenuItem
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenu
import io.projectmagnest.libui.ui.compose.statusbar.StatusBarAction
import io.projectmagnest.collections.ui.form.CollectionFormSheet
import io.projectmagnest.collections.ui.form.SectionFormSheet
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.images.ui.GridPart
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
import io.projectmagnest.collectionsui.resources.collections_section_count
import io.projectmagnest.collectionsui.resources.collections_section_menu
import io.projectmagnest.collectionsui.resources.collections_section_new
import io.projectmagnest.collectionsui.resources.collections_section_empty_message
import io.projectmagnest.collectionsui.resources.collections_section_empty_title
import io.projectmagnest.collectionsui.resources.collections_section_gone_action
import io.projectmagnest.collectionsui.resources.collections_section_gone_message
import io.projectmagnest.collectionsui.resources.collections_section_gone_message_unnamed
import io.projectmagnest.collectionsui.resources.collections_section_gone_title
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
 * MOB-LIB-6: the images of one collection, or Unsorted; MOB-LIB-14: its sections, and the images of one section.
 *
 * @param onOpenSection from its card.
 * @param onLeaving calls what it is given when the user goes to another screen.
 * @param rememberAddImages "+" with this place chosen, from the collection's id and name; `null` where it does not exist yet.
 */
@Composable
fun CollectionScreen(
    onBack: () -> Unit,
    rememberAddImages: @Composable (id: String?, name: String?, section: NamedSection?) -> (() -> Unit)?,
    onOpenImage: (id: String, grid: ImageGrid) -> Unit,
    onOpenSection: (id: String) -> Unit,
    gridReturn: GridReturn,
    onLeaving: @Composable (onLeft: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CollectionViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val header = uiState.header
    val body = uiState.body

    val section = uiState.section
    val title = when {
        uiState.id == null -> stringResource(Res.string.collections_unsorted)
        section != null -> section.name.orEmpty()
        else -> header?.name.orEmpty()
    }
    val currentOnBack by rememberUpdatedState(onBack)
    val more = stringResource(if (section == null) Res.string.collections_menu else Res.string.collections_section_menu)
    var isMenuOpen by remember { mutableStateOf(false) }
    val hasMenu = uiState.menu != null
    val selection by viewModel.selection.state.collectAsStateWithLifecycle()
    onLeaving(viewModel.selection::onEnded)
    SelectionOverlay(selection, viewModel.selection)
    val ownBar = remember(title, more, hasMenu) {
        val menu = StatusBarAction(MagnestIcons.More, more) { isMenuOpen = true }
        AppStatusBarConfig(title, onBack = { currentOnBack() }, actions = if (hasMenu) listOf(menu) else emptyList())
    }
    val moveSelected = if (uiState.canMoveToSection) viewModel::onMoveSelectedToSection else null
    SetAppStatusBar(
        selectionStatusBar(selection, viewModel.selection, isInCollection = uiState.id != null, moveSelected) { isMenuOpen = true }
            ?: ownBar,
    )
    val sectionChooser by viewModel.sectionChooser.collectAsStateWithLifecycle()
    if (selection.isActive) sectionChooser?.let { SectionChooserSheet(it, viewModel.sectionChooserIntents) }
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
            currentOnOpenImage(it, viewModel.uiState.value.grid)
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
            SectionActions(
                viewModel::onSectionsToggled,
                viewModel::onRetry,
                onOpenSection,
                viewModel::onRenameSection,
                viewModel::onDeleteSection,
            )
                .takeIf { !selection.isActive },
            onShow = { viewModel.onHiddenChanged(isHidden = false) },
        )
        val onAddImages = rememberAddImages(
            uiState.id,
            header?.name,
            section?.let { header -> header.name?.let { NamedSection(header.id, it) } },
        )
        // The sheet needs the names. Also without a connection: the images wait in the upload queue.
        if (onAddImages != null && !selection.isActive && body != CollectionBody.Gone && body != CollectionBody.SectionGone &&
            (uiState.id == null || header != null) && (section == null || section.name != null)
        ) {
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
                    val items = listOfNotNull(
                        takeOutSelectedMenuItem(selection, viewModel.selection).takeIf { uiState.canMoveToSection },
                        compressSelectedMenuItem(selection, viewModel.selection),
                    )
                    MagnestMenu(isMenuOpen, items, onDismiss = { isMenuOpen = false })
                } else {
                    Menu(menu, isMenuOpen, viewModel, viewModel.selection::onStarted) { isMenuOpen = false }
                }
            }
        }
    }
    val trashQuestion by viewModel.trashQuestion.collectAsStateWithLifecycle()
    trashQuestion?.let { HiddenTrashSheet(it, canChange = uiState.menu?.canChange == true, viewModel.trashIntents) }
    uiState.form?.let { CollectionFormSheet(it, viewModel) }
    uiState.sectionForm?.let { SectionFormSheet(it, header?.name.orEmpty(), viewModel) }
}

@Composable
private fun Menu(menu: CollectionMenu, isOpen: Boolean, intents: CollectionViewModelContract, onSelect: () -> Unit, onDismiss: () -> Unit) {
    val select = selectImagesMenuItem(menu.canSelect, onSelect)
    MagnestMenu(
        isOpen = isOpen,
        items = when (menu.kind) {
            PageKind.Unsorted -> listOf(select)
            PageKind.Section -> {
                val (rename, delete) = sectionMenuItems(menu.canChange, { intents.onRenameSection() }, { intents.onDeleteSection() })
                listOf(rename, select, delete)
            }
            PageKind.Collection -> listOfNotNull(
                MagnestMenuItem(
                    stringResource(Res.string.collections_section_new),
                    MagnestIcons.Plus,
                    isEnabled = menu.canChange,
                    onClick = intents::onNewSection,
                ).takeIf { menu.hasSections },
                MagnestMenuItem(
                    stringResource(Res.string.collections_menu_edit),
                    MagnestIcons.Edit,
                    isEnabled = menu.canChange,
                    onClick = intents::onEdit,
                ),
                menu.isHidden?.let { isHidden ->
                    MagnestMenuItem(
                        stringResource(if (isHidden) Res.string.collections_menu_show else Res.string.collections_menu_hide),
                        if (isHidden) MagnestIcons.Eye else MagnestIcons.EyeOff,
                        isEnabled = menu.canChange,
                        onClick = { intents.onHiddenChanged(!isHidden) },
                    )
                },
                select,
                MagnestMenuItem(
                    stringResource(Res.string.collections_menu_trash),
                    MagnestIcons.Trash,
                    isDestructive = true,
                    isEnabled = menu.canChange,
                    onClick = intents::onMoveToTrash,
                ),
            )
        },
        onDismiss = onDismiss,
        note = if (menu.canChange || menu.kind == PageKind.Unsorted) null else stringResource(Res.string.collections_menu_offline),
    )
}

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
    sections: SectionActions? = null,
    onShow: () -> Unit = {},
) {
    val canShow = uiState.menu?.canChange == true
    val header = uiState.header
    val section = uiState.section
    when (val body = uiState.body) {
        CollectionBody.Loading -> Box(
            Modifier.fillMaxSize().padding(bottom = LocalBottomOverlap.current),
            contentAlignment = Alignment.Center,
        ) {
            MagnestLoader(color = MagnestTheme.colors.primary)
        }
        is CollectionBody.Failure -> Column(Modifier.fillMaxSize()) {
            // What is known about the place does not need the server (MOB-LIB-13).
            if (header != null && uiState.id != null) {
                Header(
                    header,
                    section,
                    canShow,
                    onShow,
                    Modifier.padding(horizontal = MagnestTheme.dimens.spaceRegular).padding(top = MagnestTheme.dimens.spaceRegular),
                )
            }
            MagnestBlockingMessageScreen(
                title = stringResource(Res.string.collections_images_failure_title),
                message = stringResource(
                    if (body.isAllowed) Res.string.collections_images_failure_message else Res.string.collections_not_allowed,
                ),
                actions = listOf(BlockingAction(stringResource(Res.string.collections_retry), onRetry, icon = MagnestIcons.Refresh)),
                modifier = Modifier.weight(1f),
            )
        }
        CollectionBody.Gone -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.collections_gone_title),
            message = stringResource(Res.string.collections_gone_message),
            actions = listOf(BlockingAction(stringResource(Res.string.collections_gone_action), onBack)),
        )
        CollectionBody.SectionGone -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.collections_section_gone_title),
            message = header?.let { stringResource(Res.string.collections_section_gone_message, it.name) }
                ?: stringResource(Res.string.collections_section_gone_message_unnamed),
            actions = listOf(BlockingAction(stringResource(Res.string.collections_section_gone_action), onBack)),
        )
        is CollectionBody.Empty -> MagnestPullToRefresh(body.isRefreshing, onRefresh, Modifier.fillMaxSize()) {
            Column {
                if (header != null && (header.description != null || section != null || header.isHidden)) {
                    Header(
                        header,
                        section,
                        canShow,
                        onShow,
                        Modifier.padding(horizontal = MagnestTheme.dimens.spaceRegular).padding(top = MagnestTheme.dimens.spaceRegular),
                    )
                }
                EmptyMessage(isUnsorted = uiState.id == null, isSection = section != null)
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
                above = { columns ->
                    listOfNotNull(header?.let { GridPart("header") { Header(it, section, canShow, onShow) } }) +
                        body.sections?.toParts(columns, body.contactTimes, sections).orEmpty()
                },
                selection = selection,
            )
        }
    }
}

/** What is known about the place, and for a hidden collection that it is one, with the way back (MOB-LIB-15). */
@Composable
private fun Header(header: CollectionHeader, section: SectionHeader?, canShow: Boolean, onShow: () -> Unit, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    if (!header.isHidden) return HeaderText(header, section, modifier)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceTiny),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            HeaderText(header, section)
            MagnestTag(hiddenTag())
        }
        if (section == null) HiddenNotice(canShow, onShow)
    }
}

@Composable
private fun HiddenNotice(canShow: Boolean, onShow: () -> Unit) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val shape = RoundedCornerShape(dimens.radiusMedium)
    val label = stringResource(Res.string.collections_menu_show)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(dimens.borderWidth, colors.outline, shape)
            .padding(start = dimens.spaceMedium, end = dimens.spaceTiny, top = dimens.spaceTiny, bottom = dimens.spaceTiny),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MagnestIcons.EyeOff, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(dimens.iconSizeSmall))
        Text(
            text = stringResource(Res.string.collections_hidden_notice),
            style = MagnestTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(vertical = dimens.spaceSmall),
        )
        MagnestButton(
            text = stringResource(Res.string.collections_hidden_show),
            onClick = onShow,
            variant = MagnestButtonVariant.Quiet,
            size = MagnestButtonSize.Small,
            enabled = canShow,
            // "Show" alone says too little when it is read out.
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

/** "48 images · 9 sections · Peaks, ridges and the light on them."; for a section "Mountains › Peaks · 14 images". */
@Composable
private fun HeaderText(header: CollectionHeader, section: SectionHeader?, modifier: Modifier = Modifier) {
    val number = if (section == null) header.imageCount else section.imageCount
    val count = number?.let { pluralStringResource(Res.plurals.collections_image_count, it, it) }
    val texts = if (section != null) {
        listOf(listOfNotNull(header.name, section.name).joinToString(" › "), count)
    } else {
        val sections = header.sectionCount.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.collections_section_count, it, it) }
        listOf(count, sections, header.description)
    }
    Text(
        text = texts.filterNotNull().joinToString(" · "),
        style = MagnestTheme.typography.bodyMedium,
        color = MagnestTheme.colors.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun EmptyMessage(isUnsorted: Boolean, isSection: Boolean) = if (isSection) {
    MagnestEmptyMessage(
        stringResource(Res.string.collections_section_empty_title),
        stringResource(Res.string.collections_section_empty_message),
    )
} else if (isUnsorted) {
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
private fun CollectionSectionsPreview() = PreviewOf(
    CollectionBody.Content(
        listOf(0.8f, 0.6f).mapIndexed { index, ratio -> ImageTile("$index", null, ratio) },
        sections = SectionGrid(
            listOf("Peaks", "Lakes", "Forests", "Snow", "Huts").mapIndexed { index, name -> SectionCard("$index", name, 14 - index, null) },
            imagesOutside = 18,
        ),
    ),
)

@ReferenceDevicePreview
@Composable
private fun CollectionHiddenPreview() = MagnestTheme {
    val body = CollectionBody.Content(listOf(0.8f, 0.6f, 1f).mapIndexed { index, ratio -> ImageTile("$index", null, ratio) })
    val header = CollectionHeader("Memes", 23, null, isHidden = true)
    CollectionContent(CollectionUxState("a", header, body, CollectionMenu(canChange = true)), {}, {}, {}, {}, {}, GridReturn())
}

@ReferenceDevicePreview
@Composable
private fun CollectionHiddenOfflinePreview() = MagnestTheme {
    val header = CollectionHeader("Memes", 23, null, isHidden = true)
    val menu = CollectionMenu(canChange = false)
    CollectionContent(CollectionUxState("a", header, CollectionBody.Failure(), menu), {}, {}, {}, {}, {}, GridReturn())
}

@ReferenceDevicePreview
@Composable
private fun CollectionEmptyPreview() = PreviewOf(CollectionBody.Empty())

@ReferenceDevicePreview
@Composable
private fun CollectionGonePreview() = PreviewOf(CollectionBody.Gone)
