package io.projectmagnest.item.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
    HideStatusBar(isHidden = !uiState.areBarsShown)
    ItemContent(
        uiState = uiState,
        onShown = { id ->
            if (id != uiState.currentId) {
                viewModel.onShown(id)
                latestOnSeen(id)
            }
        },
        onTap = viewModel::onImageTapped,
        onRetry = viewModel::onRetry,
        onBack = onBack,
    )
}

@Composable
private fun ItemContent(
    uiState: ItemUxState,
    onShown: (id: String) -> Unit,
    onTap: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = MagnestTheme.colors
    val pages by rememberUpdatedState(uiState.pages)
    val latestOnShown by rememberUpdatedState(onShown)
    val pager = rememberPagerState(initialPage = uiState.currentIndex) { pages.size }
    LaunchedEffect(pager) {
        // By its key the pager stays on an image when others come before it. Only its own number changes then.
        snapshotFlow { pager.settledPage }.collect { page -> pages.getOrNull(page)?.let { latestOnShown(it.id) } }
    }
    Box(Modifier.fillMaxSize().background(colors.imageBackdrop)) {
        HorizontalPager(
            state = pager,
            key = { pages.getOrNull(it)?.id ?: it },
            beyondViewportPageCount = 1,
            pageSpacing = MagnestTheme.dimens.spaceRegular,
            modifier = Modifier.fillMaxSize(),
        ) { index ->
            pages.getOrNull(index)?.let { Page(it, uiState, onTap, onRetry, onBack) }
        }
        AnimatedVisibility(uiState.areBarsShown, enter = fadeIn(), exit = fadeOut()) {
            AppStatusBar(
                config = AppStatusBarConfig(title(uiState), onBack = onBack),
                backContentDescription = stringResource(Res.string.item_back),
                isOverImage = true,
            )
        }
    }
}

/** "12 of 48 · Mountains", as far as it is known. */
@Composable
private fun title(uiState: ItemUxState): String {
    val origin = when (val origin = uiState.origin) {
        ItemOrigin.Library -> stringResource(Res.string.item_library)
        ItemOrigin.Unsorted -> stringResource(Res.string.item_unsorted)
        is ItemOrigin.Collection -> origin.name
        ItemOrigin.Nowhere -> null
    }
    val place = uiState.place?.let { stringResource(Res.string.item_place, it.number, it.count) }
    return listOfNotNull(place, origin).joinToString(" · ")
}

@Composable
private fun Page(page: ItemPage, uiState: ItemUxState, onTap: () -> Unit, onRetry: () -> Unit, onBack: () -> Unit) {
    if (page.isGone) {
        Message(stringResource(Res.string.item_gone_title), stringResource(Res.string.item_gone_message)) {
            MagnestButton(stringResource(Res.string.item_back), onBack)
        }
        return
    }
    MagnestFullImage(
        smallUrl = page.smallUrl,
        largeUrl = page.mediumUrl,
        contentDescription = page.title ?: stringResource(Res.string.item_untitled),
        retryKey = uiState.contactTimes,
        modifier = Modifier.fillMaxSize().clickable(
            interactionSource = null,
            indication = null,
            onClickLabel = stringResource(if (uiState.areBarsShown) Res.string.item_hide_bars else Res.string.item_show_bars),
            onClick = onTap,
        ),
    ) { state ->
        when (state) {
            FullImageState.Loading -> MagnestLoader(MagnestTheme.colors.primary, Modifier.align(Alignment.Center))
            FullImageState.OnlySmall -> if (uiState.areBarsShown) OnlySmallNote()
            FullImageState.Failed -> Message(
                stringResource(Res.string.item_failure_title),
                stringResource(if (uiState.isAllowed) Res.string.item_failure_message else Res.string.item_not_allowed),
            ) { MagnestButton(stringResource(Res.string.item_retry), onRetry) }
            FullImageState.Small, FullImageState.Large -> Unit
        }
    }
}

@Composable
private fun BoxScope.OnlySmallNote() {
    val dimens = MagnestTheme.dimens
    Text(
        text = stringResource(Res.string.item_only_small),
        style = MagnestTheme.typography.bodySmall,
        color = MagnestTheme.colors.onImageBackdrop,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(dimens.screenEdge)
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
    ItemContent(ItemUxState(listOf(page), page.id, ItemOrigin.Collection("Mountains"), GridPlace(12, 48)), {}, {}, {}, {})
}

@ReferenceDevicePreview
@Composable
private fun ItemFailurePreview() = PreviewOf(ItemPage("a", null, null))

@ReferenceDevicePreview
@Composable
private fun ItemGonePreview() = PreviewOf(ItemPage("a", null, null, isGone = true))
