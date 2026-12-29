package io.projectmagnest.item.ui.screen

import io.projectmagnest.itemui.resources.item_compress
import io.projectmagnest.editing.CompressDialog
import io.projectmagnest.editing.SectionChooserSheet
import io.projectmagnest.editing.moveToSectionMenuItem
import io.projectmagnest.itemui.resources.item_menu_offline
import io.projectmagnest.itemui.resources.item_move_to_trash
import io.projectmagnest.libui.ui.compose.uikit.KeepBottomMessagesAbove
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import io.projectmagnest.editing.CollectionPickerActions
import io.projectmagnest.itemui.resources.item_save_to_phone
import io.projectmagnest.itemui.resources.item_more
import io.projectmagnest.itemui.resources.item_share
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenuItem
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenu
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.statusbar.StatusBarAction
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import io.projectmagnest.itemui.resources.item_only_preview
import io.projectmagnest.images.ui.FullImageFile
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.remember
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import io.projectmagnest.content.GridPlace
import io.projectmagnest.images.ui.FullImageState
import io.projectmagnest.images.ui.MagnestFullImage
import io.projectmagnest.itemui.resources.Res
import io.projectmagnest.itemui.resources.item_back
import io.projectmagnest.itemui.resources.item_failure_message
import io.projectmagnest.itemui.resources.item_failure_title
import io.projectmagnest.itemui.resources.item_gone_message
import io.projectmagnest.itemui.resources.item_gone_title
import io.projectmagnest.itemui.resources.item_hide_bars
import io.projectmagnest.itemui.resources.item_library
import io.projectmagnest.itemui.resources.item_not_allowed
import io.projectmagnest.itemui.resources.item_only_small
import io.projectmagnest.itemui.resources.item_place
import io.projectmagnest.itemui.resources.item_retry
import io.projectmagnest.itemui.resources.item_show_bars
import io.projectmagnest.itemui.resources.item_unsorted
import io.projectmagnest.itemui.resources.item_untitled
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBar
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.stringResource

/**
 * An image as large as the screen, on black, with its bars above it (MOB-LIB-7). The host gives this route the whole window
 * (PRJ-UI-05), so hiding the bars does not move the image.
 *
 * @param onSeen the image the user swiped to, for the grid below.
 */
@Composable
fun ItemScreen(onBack: () -> Unit, onSeen: (id: String) -> Unit, viewModel: ItemViewModel = metroViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val latestOnSeen by rememberUpdatedState(onSeen)
    var seen by remember { mutableStateOf(uiState.currentId) }
    LaunchedEffect(uiState.currentId) {
        if (seen != uiState.currentId) latestOnSeen(uiState.currentId)
        seen = uiState.currentId
    }
    val latestOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(uiState.isClosed) { if (uiState.isClosed) latestOnBack() }
    HideStatusBar(isHidden = !uiState.areBarsShown)
    ItemContent(
        uiState = uiState,
        onShown = viewModel::onShown,
        actions = remember(viewModel, onBack) {
            PageActions(
                viewModel::onImageTapped,
                viewModel::onDetailWanted,
                viewModel::onRetry,
                onBack,
                viewModel::onDetailsOpened,
                viewModel::onShare,
                viewModel::onSaveOpened,
                viewModel::onMoveToTrash,
                viewModel::onCompress,
                viewModel::onMoveToSection,
            )
        },
    )
    val about = uiState.about
    val chooser = uiState.chooser
    if (chooser != null) {
        ItemChooserSheet(
            chooser,
            remember(viewModel) {
                ChooserActions(
                    CollectionPickerActions(
                        viewModel::onCollectionSearch,
                        viewModel::onCollectionPicked,
                        viewModel::onNewCollection,
                        viewModel::onNewCollectionNameChange,
                        viewModel::onNewCollectionNameDone,
                        viewModel::onNewCollectionDismissed,
                    ),
                    viewModel::onChooserRetry,
                    viewModel::onChooserDone,
                    viewModel::onChooserDismissed,
                    viewModel::onChooserKept,
                    viewModel::onChooserDiscarded,
                )
            },
        )
    } else if (uiState.areDetailsOpen && about != null) {
        ItemDetailsSheet(
            about = about,
            texts = uiState.texts,
            hint = uiState.hint,
            actions = remember(viewModel) {
                TextActions(
                    viewModel::onTextChanged,
                    viewModel::onTextLeft,
                    viewModel::onTextsRetry,
                    viewModel::onConflictSolved,
                    viewModel::onRestoreAndSave,
                )
            },
            collections = uiState.collections,
            collectionActions = viewModel,
            compressing = uiState.compressing,
            canChange = uiState.canChange,
            compressActions = viewModel,
            onShare = {
                viewModel.onDetailsClosed()
                viewModel.onShare()
            },
            onTrash = viewModel::onMoveToTrashFromDetails,
            onSave = viewModel::onSaveOpened,
            onDismiss = viewModel::onDetailsClosed,
        )
    }
    val sectionChooser by viewModel.sectionChooser.collectAsStateWithLifecycle()
    // Closing the details may ask about a text first.
    if (uiState.leaving == null) sectionChooser?.let { SectionChooserSheet(it, viewModel.sectionChooserIntents) }
    uiState.leaving?.let { ItemLeavingDialog(it, viewModel::onKeepEditing, viewModel::onTextsDiscarded) }
    uiState.compressing.question?.let {
        CompressDialog(
            it,
            uiState.canChange,
            viewModel::onCompressConfirmed,
            viewModel::onCompressRetry,
            viewModel::onCompressDismissed,
        )
    }
    uiState.saveChoice?.let {
        ItemSaveSheet(it, about, viewModel::onSaveFormatChosen, viewModel::onSaveConfirmed, onDismiss = viewModel::onSaveClosed)
    }
    val openShareMenu = rememberShareMenu()
    // Not while another app is in front: the menu waits until the user is back.
    LifecycleResumeEffect(uiState.toShare) {
        uiState.toShare?.let {
            openShareMenu(it)
            viewModel.onShareOpened()
        }
        onPauseOrDispose {}
    }
}

private class PageActions(
    val onTap: () -> Unit,
    val onDetailWanted: (id: String) -> Unit,
    val onRetry: () -> Unit,
    val onBack: () -> Unit,
    val onDetails: () -> Unit,
    val onShare: () -> Unit,
    val onSave: () -> Unit,
    val onTrash: () -> Unit,
    val onCompress: () -> Unit,
    val onMoveToSection: () -> Unit,
)

@Composable
private fun ItemContent(
    uiState: ItemUxState,
    onShown: (id: String) -> Unit,
    actions: PageActions,
) {
    val colors = MagnestTheme.colors
    val pages by rememberUpdatedState(uiState.pages)
    val latestOnShown by rememberUpdatedState(onShown)
    val pager = rememberPagerState(initialPage = uiState.currentIndex) { pages.size }
    LaunchedEffect(pager) {
        // By its key the pager stays on an image when others come before it. Only its own number changes then.
        snapshotFlow { pager.settledPage }.collect { page -> pages.getOrNull(page)?.let { latestOnShown(it.id) } }
    }
    LaunchedEffect(uiState.jumps) {
        val wanted = uiState.currentId
        val index = pages.indexOfFirst { it.id == wanted }
        if (uiState.jumps > 0 && index >= 0) {
            pager.scrollToPage(index)
            latestOnShown(wanted)
        }
    }
    var isMenuOpen by remember { mutableStateOf(false) }
    var barHeight by remember { mutableIntStateOf(0) }
    val aboveBar = with(LocalDensity.current) { barHeight.toDp() }
    val systemBar = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    KeepBottomMessagesAbove(if (uiState.areBarsShown && uiState.about != null) (aboveBar - systemBar).coerceAtLeast(0.dp) else 0.dp)
    Box(Modifier.fillMaxSize().background(colors.imageBackdrop)) {
        HorizontalPager(
            state = pager,
            key = { pages.getOrNull(it)?.id ?: it },
            beyondViewportPageCount = 1,
            pageSpacing = MagnestTheme.dimens.spaceRegular,
            modifier = Modifier.fillMaxSize(),
        ) { index ->
            pages.getOrNull(index)?.let { Page(it, uiState, actions, aboveBar) }
        }
        AnimatedVisibility(uiState.areBarsShown, enter = fadeIn(), exit = fadeOut()) {
            AppStatusBar(
                config = AppStatusBarConfig(
                    title(uiState),
                    onBack = actions.onBack,
                    actions = barActions(uiState, actions, onMenu = {
                        isMenuOpen =
                            true
                    }),
                ),
                backContentDescription = stringResource(Res.string.item_back),
                isOverImage = true,
            )
        }
        Box(
            Modifier.align(
                Alignment.TopEnd,
            ).statusBarsPadding().padding(top = MagnestTheme.dimens.appBarHeight, end = MagnestTheme.dimens.spaceSmall),
        ) {
            val move = moveToSectionMenuItem(uiState.canChange, actions.onMoveToSection).takeIf { uiState.canMoveToSection }
            val save = MagnestMenuItem(stringResource(Res.string.item_save_to_phone), MagnestIcons.Download, onClick = actions.onSave)
            val trash = MagnestMenuItem(
                stringResource(Res.string.item_move_to_trash),
                MagnestIcons.Trash,
                isDestructive = true,
                isEnabled = uiState.canChange,
                onClick = actions.onTrash,
            )
            val compress = MagnestMenuItem(
                stringResource(Res.string.item_compress),
                MagnestIcons.Compress,
                isEnabled = uiState.canChange && !uiState.compressing.isRunning,
                onClick = actions.onCompress,
            ).takeIf { uiState.compressing.canCompress }
            MagnestMenu(
                isMenuOpen,
                listOfNotNull(move, save, compress, trash),
                onDismiss = { isMenuOpen = false },
                note = if (uiState.canChange) null else stringResource(Res.string.item_menu_offline),
            )
        }
        if (uiState.isPreparingShare || uiState.isMovingToTrash || uiState.compressing.isRunning) {
            MagnestLoader(
                colors.primary,
                Modifier.align(Alignment.BottomCenter).padding(bottom = aboveBar).padding(MagnestTheme.dimens.screenEdge),
            )
        }
        val about = uiState.about
        AnimatedVisibility(
            uiState.areBarsShown && about != null,
            Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            if (about != null) {
                val collection = when (val origin = uiState.origin) {
                    is ItemOrigin.Collection -> origin.name
                    is ItemOrigin.Section -> origin.collection
                    else -> null
                }
                ItemAboutBar(about, collection, actions.onDetails, Modifier.onSizeChanged { barHeight = it.height })
            }
        }
    }
}

/** Nothing can be done with an image that is gone. */
@Composable
private fun barActions(uiState: ItemUxState, actions: PageActions, onMenu: () -> Unit): List<StatusBarAction> {
    if (uiState.about == null) return emptyList()
    return listOf(
        StatusBarAction(MagnestIcons.Share, stringResource(Res.string.item_share), onClick = actions.onShare),
        StatusBarAction(MagnestIcons.More, stringResource(Res.string.item_more), onClick = onMenu),
    )
}

/** "12 of 48 · Mountains", as far as it is known. */
@Composable
private fun title(uiState: ItemUxState): String {
    val origin = when (val origin = uiState.origin) {
        ItemOrigin.Library -> stringResource(Res.string.item_library)
        ItemOrigin.Unsorted -> stringResource(Res.string.item_unsorted)
        is ItemOrigin.Collection -> origin.name
        is ItemOrigin.Section -> listOfNotNull(origin.collection, origin.name).joinToString(SECTION_SEPARATOR)
        ItemOrigin.Nowhere -> null
    }
    val place = uiState.place?.let { stringResource(Res.string.item_place, it.number, it.count) }
    return listOfNotNull(place, origin).joinToString(" · ")
}

@Composable
private fun Page(page: ItemPage, uiState: ItemUxState, actions: PageActions, aboveBar: Dp) {
    if (page.isGone) {
        Message(stringResource(Res.string.item_gone_title), stringResource(Res.string.item_gone_message)) {
            MagnestButton(stringResource(Res.string.item_back), actions.onBack)
        }
        return
    }
    val file = page.file
    MagnestFullImage(
        smallUrl = page.smallUrl,
        largeUrl = page.mediumUrl,
        size = if (page.width > 0 && page.height > 0) IntSize(page.width, page.height) else null,
        contentDescription = page.title ?: stringResource(Res.string.item_untitled),
        onClick = actions.onTap,
        onClickLabel = stringResource(if (uiState.areBarsShown) Res.string.item_hide_bars else Res.string.item_show_bars),
        file = remember(file) { (file as? ItemFile.Ready)?.let { FullImageFile(it.path, it.isAnimated) } },
        isCurrent = page.id == uiState.currentId,
        onDetailWanted = { actions.onDetailWanted(page.id) },
        onSwipedUp = actions.onDetails,
        retryKey = uiState.contactTimes,
        modifier = Modifier.fillMaxSize(),
    ) { state ->
        when (state) {
            FullImageState.Loading -> MagnestLoader(MagnestTheme.colors.primary, Modifier.align(Alignment.Center))
            FullImageState.OnlySmall -> if (uiState.areBarsShown) Note(stringResource(Res.string.item_only_small), aboveBar)
            FullImageState.Failed -> Message(
                stringResource(Res.string.item_failure_title),
                stringResource(if (uiState.hint == ItemHint.NotAllowed) Res.string.item_not_allowed else Res.string.item_failure_message),
            ) { MagnestButton(stringResource(Res.string.item_retry), actions.onRetry) }
            FullImageState.Small, FullImageState.Large -> when (file) {
                ItemFile.Loading -> MagnestLoader(
                    MagnestTheme.colors.primary,
                    Modifier.align(Alignment.BottomCenter).padding(bottom = aboveBar).padding(MagnestTheme.dimens.screenEdge),
                )
                ItemFile.Failed -> if (uiState.areBarsShown) Note(stringResource(Res.string.item_only_preview), aboveBar)
                is ItemFile.Ready, null -> Unit
            }
        }
    }
}

@Composable
private fun BoxScope.Note(text: String, aboveBar: Dp) {
    val dimens = MagnestTheme.dimens
    Text(
        text = text,
        style = MagnestTheme.typography.bodySmall,
        color = MagnestTheme.colors.onImageBackdrop,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            // The bar is as high as the navigation bar needs, too.
            .then(if (aboveBar > 0.dp) Modifier.padding(bottom = aboveBar) else Modifier.navigationBarsPadding())
            .padding(horizontal = dimens.screenEdge, vertical = dimens.spaceSmall)
            .background(MagnestTheme.colors.scrim, RoundedCornerShape(dimens.radiusSmall))
            .padding(horizontal = dimens.spaceMedium, vertical = dimens.spaceSmall),
    )
}

@Composable
private fun Message(title: String, message: String, action: @Composable () -> Unit) {
    val dimens = MagnestTheme.dimens
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = dimens.spaceXLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular, Alignment.CenterVertically),
    ) {
        Text(
            text = title,
            style = MagnestTheme.typography.headlineSmall,
            color = MagnestTheme.colors.onImageBackdrop,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = message,
            style = MagnestTheme.typography.bodyMedium,
            color = MagnestTheme.colors.onImageBackdrop,
            textAlign = TextAlign.Center,
        )
        action()
    }
}

@Composable
private fun PreviewOf(page: ItemPage) = MagnestTheme {
    ItemContent(ItemUxState(listOf(page), page.id, ItemOrigin.Collection("Mountains"), GridPlace(12, 48)), {
    }, PageActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}))
}

@ReferenceDevicePreview
@Composable
private fun ItemFailurePreview() = PreviewOf(ItemPage("a", null, null))

@ReferenceDevicePreview
@Composable
private fun ItemGonePreview() = PreviewOf(ItemPage("a", null, null, isGone = true))
