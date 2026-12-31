package io.projectmagnest.collections.ui.screen

import io.projectmagnest.libui.ui.compose.uikit.LocalBottomOverlap
import io.projectmagnest.libui.ui.compose.uikit.MagnestTag
import io.projectmagnest.editing.hiddenTag
import androidx.compose.ui.draw.alpha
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
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import io.projectmagnest.collectionsui.resources.Res
import io.projectmagnest.collectionsui.resources.collections_empty
import io.projectmagnest.collectionsui.resources.collections_failure_message
import io.projectmagnest.collectionsui.resources.collections_failure_title
import io.projectmagnest.collectionsui.resources.collections_image_count
import io.projectmagnest.collectionsui.resources.collections_load_more_failed
import io.projectmagnest.collectionsui.resources.collections_loading_more
import io.projectmagnest.collectionsui.resources.collections_not_allowed
import io.projectmagnest.collectionsui.resources.collections_refresh_failed
import io.projectmagnest.collectionsui.resources.collections_retry
import io.projectmagnest.collectionsui.resources.collections_title
import io.projectmagnest.collectionsui.resources.collections_unsorted
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.images.ui.MagnestRemoteImage
import io.projectmagnest.libui.ui.compose.paging.PagingScrollTrigger
import io.projectmagnest.libui.ui.compose.paging.pagingFooter
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.statusbar.StatusBarAction
import io.projectmagnest.collections.ui.form.CollectionFormSheet
import io.projectmagnest.collectionsui.resources.collections_new
import io.projectmagnest.collectionsui.resources.collections_offline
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
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** MOB-LIB-5: every collection with a few of its images. */
@Composable
fun CollectionsScreen(onOpen: (id: String?) -> Unit, modifier: Modifier = Modifier, viewModel: CollectionsViewModel = metroViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val title = stringResource(Res.string.collections_title)
    val newCollection = stringResource(Res.string.collections_new)
    val offline = if (uiState.isOffline) stringResource(Res.string.collections_offline) else null
    SetAppStatusBar(
        remember(title, offline, newCollection, uiState.canCreate, viewModel) {
            val new = StatusBarAction(MagnestIcons.Plus, newCollection, isEnabled = uiState.canCreate, onClick = viewModel::onNewCollection)
            AppStatusBarConfig(title, offline, actions = listOf(new))
        },
    )
    val hasRefreshFailed = (uiState.body as? CollectionsBody.Content)?.hasRefreshFailed == true
    SetAppSnackbar(
        data = if (hasRefreshFailed) refreshFailedNotice() else null,
        onRetry = viewModel::onRetry,
        onClose = viewModel::onNoticeDismissed,
        onDismiss = viewModel::onNoticeDismissed,
    )
    CollectionsContent(uiState.body, viewModel::onRefresh, viewModel::onRetry, viewModel::onLastVisibleIndex, onOpen, modifier)
    uiState.form?.let { CollectionFormSheet(it, viewModel) }
}

@Composable
private fun CollectionsContent(
    uiState: CollectionsBody,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLastVisibleIndex: (Int) -> Unit,
    onOpen: (id: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        CollectionsBody.Loading -> Box(
            modifier.fillMaxSize().padding(bottom = LocalBottomOverlap.current),
            contentAlignment = Alignment.Center,
        ) {
            MagnestLoader(color = MagnestTheme.colors.primary)
        }
        is CollectionsBody.Failure -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.collections_failure_title),
            message = stringResource(
                if (uiState.isAllowed) Res.string.collections_failure_message else Res.string.collections_not_allowed,
            ),
            actions = listOf(BlockingAction(stringResource(Res.string.collections_retry), onRetry, icon = MagnestIcons.Refresh)),
            modifier = modifier,
        )
        is CollectionsBody.Content -> MagnestPullToRefresh(uiState.isRefreshing, onRefresh, modifier.fillMaxSize()) {
            CollectionList(uiState, onRetry, onLastVisibleIndex, onOpen)
        }
    }
}

@Composable
private fun CollectionList(
    content: CollectionsBody.Content,
    onRetry: () -> Unit,
    onLastVisibleIndex: (Int) -> Unit,
    onOpen: (id: String?) -> Unit,
) {
    val dimens = MagnestTheme.dimens
    val state = rememberLazyListState()
    // The list holds on to the entry it shows first. At the top that would hide what moved above it.
    Snapshot.withoutReadObservation {
        if (state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0) state.requestScrollToItem(0)
    }
    val loadingMore = stringResource(Res.string.collections_loading_more)
    val loadMoreFailed = stringResource(Res.string.collections_load_more_failed)
    val retry = stringResource(Res.string.collections_retry)
    LazyColumn(
        state = state,
        contentPadding = PaddingValues(
            start = dimens.spaceRegular,
            top = dimens.spaceRegular,
            end = dimens.spaceRegular,
            bottom = dimens.spaceRegular + LocalBottomOverlap.current,
        ),
        verticalArrangement = Arrangement.spacedBy(dimens.screenEdge),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(content.cards, key = { it.id.orEmpty() }, contentType = { "collection" }) { CollectionCard(it, content.contactTimes, onOpen) }
        if (content.isEmpty) item(key = "empty") { NoCollections() }
        pagingFooter(content.paging, loadingMore, loadMoreFailed, retry, onRetry)
    }
    PagingScrollTrigger(state, onLastVisibleIndex)
}

@Composable
private fun CollectionCard(card: CollectionCard, contactTimes: Int, onOpen: (id: String?) -> Unit) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val shape = RoundedCornerShape(dimens.radiusLarge)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.background)
            .border(dimens.borderWidth, colors.outline, shape)
            // Read out as one button: the name and the number. The previews say nothing that these do not.
            .clickable(role = Role.Button) { onOpen(card.id) }
            .padding(dimens.spaceRegular),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(dimens.spaceSmall), Alignment.CenterVertically) {
                Text(
                    text = if (card.id == null) stringResource(Res.string.collections_unsorted) else card.name,
                    style = MagnestTheme.typography.titleMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (card.isHidden) MagnestTag(hiddenTag())
            }
            Text(
                text = pluralStringResource(Res.plurals.collections_image_count, card.imageCount, card.imageCount),
                style = MagnestTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        if (card.previewUrls.isNotEmpty()) {
            Previews(card.previewUrls, contactTimes, Modifier.alpha(if (card.isHidden) HIDDEN_ALPHA else 1f))
        }
    }
}

/** The images of a hidden collection are a little dimmed (CORE-HID-3). */
private const val HIDDEN_ALPHA = 0.55f

/** Squares of the same size, also when there are fewer than four. */
@Composable
private fun Previews(urls: List<String?>, contactTimes: Int, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(dimens.spaceTiny)) {
        repeat(CollectionEntry.PREVIEWS) { index ->
            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(dimens.radiusSmall))) {
                if (index < urls.size) {
                    MagnestRemoteImage(
                        url = urls[index],
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        retryKey = contactTimes,
                        placeholder = { Box(Modifier.fillMaxSize().background(MagnestTheme.colors.surfaceVariant)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NoCollections() = Text(
    text = stringResource(Res.string.collections_empty),
    style = MagnestTheme.typography.bodyMedium,
    color = MagnestTheme.colors.textSecondary,
    modifier = Modifier.fillMaxWidth(),
)

@Composable
private fun refreshFailedNotice() = TopSnackbarData(
    title = stringResource(Res.string.collections_refresh_failed),
    style = TopSnackbarStyle.Warning,
    icon = MagnestIcons.AlertTriangle,
    showRetry = true,
    showClose = true,
)

private val PreviewCards = listOf(
    CollectionCard(null, "", 12, List(4) { null }),
    CollectionCard("a", "Mountains", 48, List(4) { null }),
    CollectionCard("b", "A name that is much too long for one line of the screen", 1, List(1) { null }, isHidden = true),
    CollectionCard("c", "Night skies", 0, emptyList()),
)

@ReferenceDevicePreview
@Composable
private fun CollectionsContentPreview() = MagnestTheme { CollectionsContent(CollectionsBody.Content(PreviewCards), {}, {}, {}, {}) }

@ReferenceDevicePreview
@Composable
private fun CollectionsEmptyPreview() = MagnestTheme {
    CollectionsContent(CollectionsBody.Content(PreviewCards.take(1), isEmpty = true), {}, {}, {}, {})
}

@ReferenceDevicePreview
@Composable
private fun CollectionsFailurePreview() = MagnestTheme { CollectionsContent(CollectionsBody.Failure(), {}, {}, {}, {}) }
