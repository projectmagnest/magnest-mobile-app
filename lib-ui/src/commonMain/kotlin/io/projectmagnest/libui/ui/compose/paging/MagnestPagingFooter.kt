package io.projectmagnest.libui.ui.compose.paging

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.preview.ReferenceWidthPreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.libcommon.paging.PagingState

/**
 * The footer a paginated list appends under its loaded rows, chosen from the pager's state:
 * appending → [MagnestPagingLoadingItem]; append failed → [MagnestPagingRetryItem]; otherwise
 * nothing. A first-page failure is not a footer: without rows it is the screen's full-body failure state, over the rows of a
 * failed reload it is a notice.
 *
 * Texts come from the caller (the feature owns its strings); the look comes from the theme tokens, so a
 * redesign changes this file only.
 *
 * ```
 * LazyColumn(state = listState) {
 *     items(uiState.rows, key = { it.id }) { Row(it) }
 *     pagingFooter(uiState.paging, loadingText, errorText, retryText, onRetry = viewModel::onRetry)
 * }
 * PagingScrollTrigger(listState, viewModel::onLastVisibleIndex)
 * ```
 */
fun LazyListScope.pagingFooter(
    state: PagingState<*, *>,
    loadingText: String,
    errorText: String,
    retryText: String,
    onRetry: () -> Unit,
) {
    when {
        state.isAppending -> item(key = FOOTER_KEY, contentType = FOOTER_KEY) {
            MagnestPagingLoadingItem(text = loadingText)
        }
        state.appendFailure != null -> item(key = FOOTER_KEY, contentType = FOOTER_KEY) {
            MagnestPagingRetryItem(message = errorText, actionText = retryText, onRetry = onRetry)
        }
        else -> Unit
    }
}

/** The same footer for a grid with columns of their own, across all of them. */
fun LazyStaggeredGridScope.pagingFooter(
    state: PagingState<*, *>,
    loadingText: String,
    errorText: String,
    retryText: String,
    onRetry: () -> Unit,
) {
    if (!state.isAppending && state.appendFailure == null) return
    item(key = FOOTER_KEY, contentType = FOOTER_KEY, span = StaggeredGridItemSpan.FullLine) {
        if (state.isAppending) {
            MagnestPagingLoadingItem(text = loadingText)
        } else {
            MagnestPagingRetryItem(message = errorText, actionText = retryText, onRetry = onRetry)
        }
    }
}

/** One stable key for whichever footer is shown, so swapping loading ↔ retry does not jump the scroll position. */
private const val FOOTER_KEY = "paging-footer"

/** "The next page is on its way." A tinted full-width band with the loader and a label. */
@Composable
fun MagnestPagingLoadingItem(
    text: String,
    modifier: Modifier = Modifier,
) {
    val dimens = MagnestTheme.dimens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MagnestTheme.colors.primaryContainer)
            // A minimum, so a translated label may wrap.
            .heightIn(min = dimens.touchTarget)
            .padding(horizontal = dimens.screenEdge, vertical = dimens.spaceSmall),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MagnestLoader(color = MagnestTheme.colors.primary, diameter = dimens.iconSize)
        Text(
            text = text,
            style = MagnestTheme.typography.bodyMedium,
            color = MagnestTheme.colors.onPrimaryContainer,
            modifier = Modifier.padding(start = dimens.spaceSmall),
        )
    }
}

/**
 * "The next page could not be loaded." A soft error band explaining itself over a retry button — the list above
 * it is untouched and still usable, which is the whole point of separating append from refresh failures.
 */
@Composable
fun MagnestPagingRetryItem(
    message: String,
    actionText: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = MagnestTheme.dimens
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MagnestTheme.colors.errorContainer)
            .padding(horizontal = dimens.screenEdge, vertical = dimens.spaceMedium),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
    ) {
        Text(
            text = message,
            style = MagnestTheme.typography.bodyMedium,
            color = MagnestTheme.colors.onErrorContainer,
            textAlign = TextAlign.Center,
        )
        MagnestButton(
            text = actionText,
            onClick = onRetry,
            variant = MagnestButtonVariant.Negative,
            icon = MagnestIcons.Refresh,
        )
    }
}

@ReferenceWidthPreview
@Composable
private fun MagnestPagingLoadingItemPreview() = MagnestTheme {
    MagnestPagingLoadingItem(text = "Loading more…")
}

@ReferenceWidthPreview
@Composable
private fun MagnestPagingRetryItemPreview() = MagnestTheme {
    MagnestPagingRetryItem(message = "Could not load more items", actionText = "Retry", onRetry = {})
}
