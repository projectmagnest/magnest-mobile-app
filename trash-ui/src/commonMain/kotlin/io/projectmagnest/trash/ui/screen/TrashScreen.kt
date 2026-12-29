package io.projectmagnest.trash.ui.screen

import io.projectmagnest.trashui.resources.trash_delete_hidden_collection_text
import io.projectmagnest.trashui.resources.trash_with_it
import io.projectmagnest.libui.ui.compose.uikit.MagnestTag
import io.projectmagnest.editing.hiddenTag
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.TrashSummary
import io.projectmagnest.editing.SelectionBackHandler
import io.projectmagnest.editing.selectImageLabel
import io.projectmagnest.editing.selectionStatusBar
import io.projectmagnest.images.ui.GridPart
import io.projectmagnest.images.ui.GridReturn
import io.projectmagnest.images.ui.GridSelection
import io.projectmagnest.images.ui.ImageGridTexts
import io.projectmagnest.images.ui.ImageTile
import io.projectmagnest.images.ui.MagnestImageGrid
import io.projectmagnest.images.ui.MagnestRemoteImage
import io.projectmagnest.images.ui.TileNote
import io.projectmagnest.libui.ui.compose.paging.PagingScrollTrigger
import io.projectmagnest.libui.ui.compose.paging.pagingFooter
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.statusbar.StatusBarAction
import io.projectmagnest.libui.ui.compose.uikit.BlockingAction
import io.projectmagnest.libui.ui.compose.uikit.MagnestBlockingMessageScreen
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestDialog
import io.projectmagnest.libui.ui.compose.uikit.MagnestEmptyMessage
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.compose.uikit.MagnestPullToRefresh
import io.projectmagnest.libui.ui.compose.uikit.MagnestSegmentedControl
import io.projectmagnest.libui.ui.compose.uikit.SetAppSnackbar
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarData
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarStyle
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.text.day
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.trash.domain.SOON_DAYS
import io.projectmagnest.trashui.resources.Res
import io.projectmagnest.trashui.resources.trash_cancel
import io.projectmagnest.trashui.resources.trash_collection_count
import io.projectmagnest.trashui.resources.trash_collections
import io.projectmagnest.trashui.resources.trash_days_left
import io.projectmagnest.trashui.resources.trash_delete
import io.projectmagnest.trashui.resources.trash_delete_collection_text
import io.projectmagnest.trashui.resources.trash_delete_collection_title
import io.projectmagnest.trashui.resources.trash_delete_images_text
import io.projectmagnest.trashui.resources.trash_delete_images_title
import io.projectmagnest.trashui.resources.trash_deleted_at
import io.projectmagnest.trashui.resources.trash_empty
import io.projectmagnest.trashui.resources.trash_empty_description
import io.projectmagnest.trashui.resources.trash_empty_text
import io.projectmagnest.trashui.resources.trash_empty_title
import io.projectmagnest.trashui.resources.trash_emptying
import io.projectmagnest.trashui.resources.trash_failure_message
import io.projectmagnest.trashui.resources.trash_failure_title
import io.projectmagnest.trashui.resources.trash_image_count
import io.projectmagnest.trashui.resources.trash_images
import io.projectmagnest.trashui.resources.trash_images_and_collections
import io.projectmagnest.trashui.resources.trash_kept
import io.projectmagnest.trashui.resources.trash_load_more_failed
import io.projectmagnest.trashui.resources.trash_loading_more
import io.projectmagnest.trashui.resources.trash_no_collections
import io.projectmagnest.trashui.resources.trash_no_images
import io.projectmagnest.trashui.resources.trash_not_allowed
import io.projectmagnest.trashui.resources.trash_nothing_text
import io.projectmagnest.trashui.resources.trash_nothing_title
import io.projectmagnest.trashui.resources.trash_offline
import io.projectmagnest.trashui.resources.trash_refresh_failed
import io.projectmagnest.trashui.resources.trash_restore
import io.projectmagnest.trashui.resources.trash_retry
import io.projectmagnest.trashui.resources.trash_title
import io.projectmagnest.trashui.resources.trash_untitled
import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.editing.SelectingContract
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** @param onLeaving calls what it is given when the user goes to another screen. */
@Composable
fun TrashScreen(
    onBack: () -> Unit,
    onOpenImage: (id: String) -> Unit,
    onLeaving: @Composable (onLeft: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TrashViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selection by viewModel.selection.state.collectAsStateWithLifecycle()
    onLeaving(viewModel.selection::onEnded)
    SelectionBackHandler(selection, viewModel.selection)

    val title = stringResource(Res.string.trash_title)
    val subtitle = if (uiState.isEmptying) stringResource(Res.string.trash_emptying) else null
    val empty = stringResource(Res.string.trash_empty)
    val emptyDescription = stringResource(Res.string.trash_empty_description)
    val currentOnBack by rememberUpdatedState(onBack)
    val ownBar = remember(title, subtitle, uiState.canEmpty, viewModel) {
        val action = StatusBarAction(
            MagnestIcons.Trash,
            emptyDescription,
            label = empty,
            isEnabled = uiState.canEmpty,
            isDestructive = true,
            onClick = viewModel::onEmpty,
        )
        AppStatusBarConfig(title, subtitle, onBack = { currentOnBack() }, actions = listOf(action))
    }
    val restore = stringResource(Res.string.trash_restore)
    val delete = stringResource(Res.string.trash_delete)
    val actions = remember(selection.canAct, viewModel) {
        listOf(
            StatusBarAction(MagnestIcons.Undo, restore, isEnabled = selection.canAct, onClick = viewModel::onRestoreSelected),
            StatusBarAction(MagnestIcons.Trash, delete, isEnabled = selection.canAct, onClick = viewModel::onDeleteSelected),
        )
    }
    SetAppStatusBar(selectionStatusBar(selection, viewModel.selection, actions) ?: ownBar)
    SetAppSnackbar(
        data = if ((uiState.body as? TrashBody.Content)?.hasRefreshFailed == true) refreshFailedNotice() else null,
        onRetry = viewModel::onRetry,
        onClose = viewModel::onNoticeDismissed,
        onDismiss = viewModel::onNoticeDismissed,
    )

    val gridSelection = GridSelection(
        selection.ids,
        selection.isActive,
        selectImageLabel(),
        viewModel.selection::onToggled,
        viewModel.selection::onSelected,
    )
    TrashContent(uiState, viewModel, onOpenImage, gridSelection, modifier)
    val question = uiState.question
    if (question != null) {
        DeleteDialog(question, viewModel::onConfirmed, viewModel::onQuestionDismissed)
    } else {
        uiState.opened?.let { CollectionSheet(it, uiState.canEdit, viewModel) }
    }
}

@Composable
private fun TrashContent(
    uiState: TrashUxState,
    intents: TrashViewModelContract,
    onOpenImage: (id: String) -> Unit,
    selection: GridSelection,
    modifier: Modifier = Modifier,
) {
    val dimens = MagnestTheme.dimens
    when (val body = uiState.body) {
        TrashBody.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MagnestLoader(color = MagnestTheme.colors.primary)
        }
        is TrashBody.Failure -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.trash_failure_title),
            message = stringResource(if (body.isAllowed) Res.string.trash_failure_message else Res.string.trash_not_allowed),
            actions = listOf(BlockingAction(stringResource(Res.string.trash_retry), intents::onRetry, icon = MagnestIcons.Refresh)),
            modifier = modifier,
        )
        is TrashBody.Empty -> MagnestPullToRefresh(body.isRefreshing, intents::onRefresh, modifier.fillMaxSize()) {
            if (body.isAll) {
                MagnestEmptyMessage(stringResource(Res.string.trash_nothing_title), stringResource(Res.string.trash_nothing_text))
            } else {
                Column {
                    Header(uiState, intents::onTab, Modifier.padding(dimens.spaceRegular))
                    val text = if (uiState.tab == TrashTab.Images) Res.string.trash_no_images else Res.string.trash_no_collections
                    Text(
                        stringResource(text),
                        style = MagnestTheme.typography.bodyMedium,
                        color = MagnestTheme.colors.textSecondary,
                        modifier = Modifier.padding(horizontal = dimens.spaceRegular),
                    )
                }
            }
        }
        is TrashBody.Content -> MagnestPullToRefresh(body.isRefreshing, intents::onRefresh, modifier.fillMaxSize()) {
            when (val rows = body.rows) {
                is TrashRows.Images -> MagnestImageGrid(
                    tiles = rows.tiles,
                    paging = body.paging,
                    contactTimes = body.contactTimes,
                    texts = ImageGridTexts(
                        untitled = stringResource(Res.string.trash_untitled),
                        loadingMore = stringResource(Res.string.trash_loading_more),
                        loadMoreFailed = stringResource(Res.string.trash_load_more_failed),
                        retry = stringResource(Res.string.trash_retry),
                    ),
                    onRetry = intents::onRetry,
                    onLastVisibleIndex = intents::onLastVisibleIndex,
                    onOpen = onOpenImage,
                    gridReturn = remember { GridReturn() },
                    above = { listOf(GridPart("header") { Header(uiState, intents::onTab) }) },
                    selection = selection,
                    note = { id -> rows.daysLeft[id]?.let { TileNote(daysLeftText(it), isUrgent = it <= SOON_DAYS) } },
                )
                is TrashRows.Collections -> CollectionList(rows.cards, body, intents) { Header(uiState, intents::onTab) }
            }
        }
    }
}

@Composable
internal fun daysLeftText(days: Int): String = pluralStringResource(Res.plurals.trash_days_left, days, days)

/** How long things are kept, and the tabs with their numbers. */
@Composable
private fun Header(uiState: TrashUxState, onTab: (TrashTab) -> Unit, modifier: Modifier = Modifier) = Column(
    modifier,
    verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceRegular),
) {
    val summary = uiState.summary
    if (summary != null) {
        Text(
            pluralStringResource(Res.plurals.trash_kept, summary.days, summary.days),
            style = MagnestTheme.typography.bodyMedium,
            color = MagnestTheme.colors.onSurfaceVariant,
        )
    }
    if (!uiState.canEdit) {
        Text(
            stringResource(Res.string.trash_offline),
            style = MagnestTheme.typography.bodyMedium,
            color = MagnestTheme.colors.textSecondary,
        )
    }
    MagnestSegmentedControl(
        options = listOf(
            stringResource(Res.string.trash_images) + summary?.images.inBrackets(),
            stringResource(Res.string.trash_collections) + summary?.collections.inBrackets(),
        ),
        selected = uiState.tab.ordinal,
        onSelect = { onTab(TrashTab.entries[it]) },
    )
}

private fun Int?.inBrackets() = if (this == null) "" else " ($this)"

@Composable
private fun CollectionList(
    cards: List<TrashedCard>,
    body: TrashBody.Content,
    intents: TrashViewModelContract,
    header: @Composable () -> Unit,
) {
    val dimens = MagnestTheme.dimens
    val state = rememberLazyListState()
    val loadingMore = stringResource(Res.string.trash_loading_more)
    val loadMoreFailed = stringResource(Res.string.trash_load_more_failed)
    val retry = stringResource(Res.string.trash_retry)
    LazyColumn(
        state = state,
        contentPadding = PaddingValues(dimens.spaceRegular),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "header") { header() }
        items(cards, key = { it.id }) { CollectionCard(it, body.contactTimes, intents::onCollection) }
        pagingFooter(body.paging, loadingMore, loadMoreFailed, retry, intents::onRetry)
    }
    PagingScrollTrigger(state, intents::onLastVisibleIndex)
}

@Composable
private fun CollectionCard(card: TrashedCard, contactTimes: Int, onClick: (id: String) -> Unit) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val shape = RoundedCornerShape(dimens.radiusLarge)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.background)
            .border(dimens.borderWidth, colors.outline, shape)
            .clickable(role = Role.Button) { onClick(card.id) }
            .padding(dimens.spaceRegular),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(dimens.spaceSmall), Alignment.CenterVertically) {
                Text(
                    text = card.name,
                    style = MagnestTheme.typography.titleMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (card.isHidden) MagnestTag(hiddenTag())
            }
            Text(
                text = daysLeftText(card.daysLeft),
                style = MagnestTheme.typography.bodySmall,
                color = if (card.daysLeft <= SOON_DAYS) colors.errorText else colors.textSecondary,
                maxLines = 1,
            )
        }
        Text(
            card.imagesText(),
            style = MagnestTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        if (card.previewUrls.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceTiny)) {
                repeat(CollectionEntry.PREVIEWS) { index ->
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(dimens.radiusSmall))) {
                        if (index < card.previewUrls.size) {
                            MagnestRemoteImage(card.previewUrls[index], null, Modifier.fillMaxSize(), retryKey = contactTimes)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionSheet(card: TrashedCard, canEdit: Boolean, intents: TrashViewModelContract) =
    MagnestBottomSheet(onDismissRequest = intents::onCollectionClosed) {
        val dimens = MagnestTheme.dimens
        val typography = MagnestTheme.typography
        val colors = MagnestTheme.colors
        Column(
            Modifier.padding(start = dimens.screenEdge, end = dimens.screenEdge, bottom = dimens.spaceLarge),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
        ) {
            Text(card.name, style = typography.titleLarge, color = colors.onSurface, modifier = Modifier.semantics { heading() })
            if (card.isHidden) MagnestTag(hiddenTag())
            val deleted = stringResource(Res.string.trash_deleted_at, day(card.deletedAt))
            Text(
                listOf(card.imagesText(), deleted, daysLeftText(card.daysLeft)).joinToString(" · "),
                style = typography.bodyMedium,
                color = colors.textSecondary,
            )
            if (!canEdit) Text(stringResource(Res.string.trash_offline), style = typography.bodyMedium, color = colors.textSecondary)
            MagnestButton(
                stringResource(Res.string.trash_restore),
                intents::onRestoreCollection,
                Modifier.fillMaxWidth(),
                icon = MagnestIcons.Undo,
                enabled = canEdit,
            )
            MagnestButton(
                stringResource(Res.string.trash_delete),
                intents::onDeleteCollection,
                Modifier.fillMaxWidth(),
                variant = MagnestButtonVariant.Negative,
                icon = MagnestIcons.Trash,
                enabled = canEdit,
            )
        }
    }

/** Those in the trash are told apart: the number of the others alone would look wrong. */
@Composable
private fun TrashedCard.imagesText(): String {
    val count = pluralStringResource(Res.plurals.trash_image_count, imageCount, imageCount)
    if (imagesTrashedWithIt == 0) return count
    return stringResource(Res.string.trash_with_it, count, imagesTrashedWithIt)
}

/** Before anything is deleted for good: how much, and that it cannot be undone. */
@Composable
internal fun DeleteDialog(question: DeleteQuestion, onConfirm: () -> Unit, onDismiss: () -> Unit) = MagnestDialog(
    title = when (question) {
        is DeleteQuestion.Images -> pluralStringResource(Res.plurals.trash_delete_images_title, question.count, question.count)
        is DeleteQuestion.Collection -> stringResource(Res.string.trash_delete_collection_title, question.name)
        is DeleteQuestion.Everything -> stringResource(Res.string.trash_empty_title)
    },
    message = when (question) {
        is DeleteQuestion.Images -> pluralStringResource(Res.plurals.trash_delete_images_text, question.count)
        is DeleteQuestion.Collection -> stringResource(
            if (question.isHidden) Res.string.trash_delete_hidden_collection_text else Res.string.trash_delete_collection_text,
        )
        is DeleteQuestion.Everything -> stringResource(Res.string.trash_empty_text, question.summary.text())
    },
    onDismissRequest = onDismiss,
    showClose = false,
) {
    val confirm = if (question is DeleteQuestion.Everything) Res.string.trash_empty_description else Res.string.trash_delete
    MagnestButton(stringResource(Res.string.trash_cancel), onDismiss, Modifier.fillMaxWidth(), variant = MagnestButtonVariant.Secondary)
    MagnestButton(stringResource(confirm), onConfirm, Modifier.fillMaxWidth(), variant = MagnestButtonVariant.Negative)
}

@Composable
private fun TrashSummary.text(): String {
    val images = pluralStringResource(Res.plurals.trash_image_count, images, images)
    val collections = pluralStringResource(Res.plurals.trash_collection_count, collections, collections)
    return when {
        this.collections == 0 -> images
        this.images == 0 -> collections
        else -> stringResource(Res.string.trash_images_and_collections, images, collections)
    }
}

@Composable
private fun refreshFailedNotice() = TopSnackbarData(
    title = stringResource(Res.string.trash_refresh_failed),
    style = TopSnackbarStyle.Warning,
    icon = MagnestIcons.AlertTriangle,
    showRetry = true,
    showClose = true,
)

private val PreviewSummary = TrashSummary(days = 30, images = 6, collections = 1)

@ReferenceDevicePreview
@Composable
private fun TrashImagesPreview() = MagnestTheme {
    val tiles = listOf(0.8f, 0.6f, 1f, 0.77f, 0.71f, 1.25f).mapIndexed { index, ratio -> ImageTile("$index", null, ratio) }
    val body = TrashBody.Content(TrashRows.Images(tiles, tiles.associate { it.id to it.id.toInt() + 2 }))
    val selection = GridSelection(emptySet(), isActive = false, label = "", onToggle = {}, onSelect = {})
    TrashContent(TrashUxState(summary = PreviewSummary, body = body, canEdit = true), NoTrashIntents, {}, selection)
}

@ReferenceDevicePreview
@Composable
private fun TrashCollectionsPreview() = MagnestTheme {
    val card = TrashedCard("a", "Mountains", 48, List(4) { null }, Instant.fromEpochSeconds(0), daysLeft = 2)
    val body = TrashBody.Content(TrashRows.Collections(listOf(card)))
    val selection = GridSelection(emptySet(), isActive = false, label = "", onToggle = {}, onSelect = {})
    TrashContent(TrashUxState(TrashTab.Collections, PreviewSummary, body, canEdit = true), NoTrashIntents, {}, selection)
}

private object NoTrashIntents : TrashViewModelContract {
    override val uiState = MutableStateFlow(TrashUxState())
    override val selection: SelectingContract get() = error("only for previews")
    override fun onTab(tab: TrashTab) = Unit
    override fun onRefresh() = Unit
    override fun onRetry() = Unit
    override fun onNoticeDismissed() = Unit
    override fun onLastVisibleIndex(index: Int) = Unit
    override fun onRestoreSelected() = Unit
    override fun onDeleteSelected() = Unit
    override fun onCollection(id: String) = Unit
    override fun onCollectionClosed() = Unit
    override fun onRestoreCollection() = Unit
    override fun onDeleteCollection() = Unit
    override fun onEmpty() = Unit
    override fun onConfirmed() = Unit
    override fun onQuestionDismissed() = Unit
}
