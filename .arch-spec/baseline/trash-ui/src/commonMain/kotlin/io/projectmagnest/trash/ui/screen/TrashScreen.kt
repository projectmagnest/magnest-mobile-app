package io.projectmagnest.trash.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.trashui.resources.Res
import io.projectmagnest.trashui.resources.trash_empty_message
import io.projectmagnest.trashui.resources.trash_empty_title
import io.projectmagnest.trashui.resources.trash_failure_message
import io.projectmagnest.trashui.resources.trash_failure_title
import io.projectmagnest.trashui.resources.trash_items_count
import io.projectmagnest.trashui.resources.trash_refresh
import io.projectmagnest.trashui.resources.trash_refresh_failed
import io.projectmagnest.trashui.resources.trash_retry
import io.projectmagnest.trashui.resources.trash_title
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.statusbar.StatusBarAction
import io.projectmagnest.libui.ui.compose.uikit.BlockingAction
import io.projectmagnest.libui.ui.compose.uikit.SetAppSnackbar
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarData
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestBlockingMessageScreen
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/**
 * Stateful entry of the trash screen: collects the ViewModel, declares the host chrome, wires
 * navigation callbacks, then hands plain [TrashUxState] to the stateless [TrashContent].
 *
 * @param onBack `null` when there is nothing to go back to (the screen is the start destination).
 */
@Composable
fun TrashScreen(
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    viewModel: TrashViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Host chrome: the app bar and the screen banner are declared here, drawn by the host.
    val title = stringResource(Res.string.trash_title)
    val refreshLabel = stringResource(Res.string.trash_refresh)
    val hasBack = onBack != null
    val barConfig = remember(title, refreshLabel, hasBack, viewModel) {
        AppStatusBarConfig(
            title = title,
            onBack = if (hasBack) viewModel::onBackRequested else null,
            actions = listOf(StatusBarAction(MagnestIcons.Refresh, refreshLabel, viewModel::onRefresh)),
        )
    }
    SetAppStatusBar(barConfig)
    SetAppSnackbar(
        data = (uiState as? TrashUxState.Content)?.notice?.toSnackbarData(),
        onClose = viewModel::onNoticeDismissed,
        onDismiss = viewModel::onNoticeDismissed,
    )

    // Navigation seam: the ViewModel decides, these lambdas (from registerGraph) execute.
    val latestOnBack by rememberUpdatedState(onBack)
    DisposableEffect(viewModel) {
        viewModel.uiCallbacks = object : TrashViewModelContract.UiCallbacks {
            override fun goBack() {
                latestOnBack?.invoke()
            }
        }
        onDispose { viewModel.uiCallbacks = null }
    }

    TrashContent(uiState = uiState, onRetry = viewModel::onRetry, modifier = modifier)
}

/** Stateless body: renders a [TrashUxState] and forwards intents. Previews call it directly. */
@Composable
private fun TrashContent(
    uiState: TrashUxState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        TrashUxState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MagnestLoader(color = MagnestTheme.colors.primary)
        }
        TrashUxState.Failure -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.trash_failure_title),
            message = stringResource(Res.string.trash_failure_message),
            actions = listOf(
                BlockingAction(
                    stringResource(Res.string.trash_retry),
                    onRetry,
                    icon = MagnestIcons.Refresh,
                ),
            ),
            modifier = modifier,
        )
        is TrashUxState.Content -> Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(MagnestTheme.dimens.screenEdge),
            verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall),
        ) {
            if (uiState.isEmpty) {
                Text(
                    text = stringResource(Res.string.trash_empty_title),
                    style = MagnestTheme.typography.headlineSmall,
                    color = MagnestTheme.colors.onBackground,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(Res.string.trash_empty_message),
                    style = MagnestTheme.typography.bodyLarge,
                    color = MagnestTheme.colors.textSecondary,
                )
            } else {
                Text(
                    text = stringResource(Res.string.trash_items_count, uiState.itemCount),
                    style = MagnestTheme.typography.titleMedium,
                    color = MagnestTheme.colors.onBackground,
                )
            }
        }
    }
}

/** Notice → banner mapping stays in the composable layer, so the ViewModel never resolves strings. */
@Composable
private fun TrashNotice.toSnackbarData(): TopSnackbarData = when (this) {
    TrashNotice.RefreshFailed -> TopSnackbarData(
        title = stringResource(Res.string.trash_refresh_failed),
        style = TopSnackbarStyle.Warning,
        icon = MagnestIcons.AlertTriangle,
        showClose = true,
    )
}

@ReferenceDevicePreview
@Composable
private fun TrashEmptyPreview() = MagnestTheme {
    TrashContent(uiState = TrashUxState.Content(itemCount = 0), onRetry = {})
}

@ReferenceDevicePreview
@Composable
private fun TrashContentPreview() = MagnestTheme {
    TrashContent(uiState = TrashUxState.Content(itemCount = 12), onRetry = {})
}

@ReferenceDevicePreview
@Composable
private fun TrashFailurePreview() = MagnestTheme {
    TrashContent(uiState = TrashUxState.Failure, onRetry = {})
}
