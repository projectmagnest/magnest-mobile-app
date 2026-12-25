package io.projectmagnest.connect.ui.screen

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
import io.projectmagnest.connectui.resources.Res
import io.projectmagnest.connectui.resources.connect_empty_message
import io.projectmagnest.connectui.resources.connect_empty_title
import io.projectmagnest.connectui.resources.connect_failure_message
import io.projectmagnest.connectui.resources.connect_failure_title
import io.projectmagnest.connectui.resources.connect_items_count
import io.projectmagnest.connectui.resources.connect_refresh
import io.projectmagnest.connectui.resources.connect_refresh_failed
import io.projectmagnest.connectui.resources.connect_retry
import io.projectmagnest.connectui.resources.connect_title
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
 * Stateful entry of the connect screen: collects the ViewModel, declares the host chrome, wires
 * navigation callbacks, then hands plain [ConnectUxState] to the stateless [ConnectContent].
 *
 * @param onBack `null` when there is nothing to go back to (the screen is the start destination).
 */
@Composable
fun ConnectScreen(
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    viewModel: ConnectViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Host chrome: the app bar and the screen banner are declared here, drawn by the host.
    val title = stringResource(Res.string.connect_title)
    val refreshLabel = stringResource(Res.string.connect_refresh)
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
        data = (uiState as? ConnectUxState.Content)?.notice?.toSnackbarData(),
        onClose = viewModel::onNoticeDismissed,
        onDismiss = viewModel::onNoticeDismissed,
    )

    // Navigation seam: the ViewModel decides, these lambdas (from registerGraph) execute.
    val latestOnBack by rememberUpdatedState(onBack)
    DisposableEffect(viewModel) {
        viewModel.uiCallbacks = object : ConnectViewModelContract.UiCallbacks {
            override fun goBack() {
                latestOnBack?.invoke()
            }
        }
        onDispose { viewModel.uiCallbacks = null }
    }

    ConnectContent(uiState = uiState, onRetry = viewModel::onRetry, modifier = modifier)
}

/** Stateless body: renders a [ConnectUxState] and forwards intents. Previews call it directly. */
@Composable
private fun ConnectContent(
    uiState: ConnectUxState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        ConnectUxState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MagnestLoader(color = MagnestTheme.colors.primary)
        }
        ConnectUxState.Failure -> MagnestBlockingMessageScreen(
            title = stringResource(Res.string.connect_failure_title),
            message = stringResource(Res.string.connect_failure_message),
            actions = listOf(
                BlockingAction(
                    stringResource(Res.string.connect_retry),
                    onRetry,
                    icon = MagnestIcons.Refresh,
                ),
            ),
            modifier = modifier,
        )
        is ConnectUxState.Content -> Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(MagnestTheme.dimens.screenEdge),
            verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall),
        ) {
            if (uiState.isEmpty) {
                Text(
                    text = stringResource(Res.string.connect_empty_title),
                    style = MagnestTheme.typography.headlineSmall,
                    color = MagnestTheme.colors.onBackground,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(Res.string.connect_empty_message),
                    style = MagnestTheme.typography.bodyLarge,
                    color = MagnestTheme.colors.textSecondary,
                )
            } else {
                Text(
                    text = stringResource(Res.string.connect_items_count, uiState.itemCount),
                    style = MagnestTheme.typography.titleMedium,
                    color = MagnestTheme.colors.onBackground,
                )
            }
        }
    }
}

/** Notice → banner mapping stays in the composable layer, so the ViewModel never resolves strings. */
@Composable
private fun ConnectNotice.toSnackbarData(): TopSnackbarData = when (this) {
    ConnectNotice.RefreshFailed -> TopSnackbarData(
        title = stringResource(Res.string.connect_refresh_failed),
        style = TopSnackbarStyle.Warning,
        icon = MagnestIcons.AlertTriangle,
        showClose = true,
    )
}

@ReferenceDevicePreview
@Composable
private fun ConnectEmptyPreview() = MagnestTheme {
    ConnectContent(uiState = ConnectUxState.Content(itemCount = 0), onRetry = {})
}

@ReferenceDevicePreview
@Composable
private fun ConnectContentPreview() = MagnestTheme {
    ConnectContent(uiState = ConnectUxState.Content(itemCount = 12), onRetry = {})
}

@ReferenceDevicePreview
@Composable
private fun ConnectFailurePreview() = MagnestTheme {
    ConnectContent(uiState = ConnectUxState.Failure, onRetry = {})
}
