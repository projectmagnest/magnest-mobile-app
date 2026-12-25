package io.projectmagnest.connect.ui.homenetwork

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.connect.ui.components.ScreenBadge
import io.projectmagnest.connect.ui.components.withMonoAddresses
import io.projectmagnest.connectui.resources.Res
import io.projectmagnest.connectui.resources.connect_home_network_continue
import io.projectmagnest.connectui.resources.connect_home_network_other_address
import io.projectmagnest.connectui.resources.connect_home_network_refused_address
import io.projectmagnest.connectui.resources.connect_home_network_refused_help
import io.projectmagnest.connectui.resources.connect_home_network_refused_title
import io.projectmagnest.connectui.resources.connect_home_network_settings
import io.projectmagnest.connectui.resources.connect_home_network_title
import io.projectmagnest.connectui.resources.connect_home_network_why
import io.projectmagnest.connectui.resources.connect_home_network_without
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/**
 * Why Android asks about the home network, before it asks; afterwards the way out when the answer was "no" (MOB-CONN-4).
 *
 * @param onAllowed also after a change in the phone's settings.
 */
@Composable
fun HomeNetworkScreen(
    onAllowed: (address: String) -> Unit,
    onUseAnotherAddress: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeNetworkViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val latestOnAllowed by rememberUpdatedState(onAllowed)
    val permission = rememberHomeNetworkPermission(onAnswered = viewModel::onAnswered)
    DisposableEffect(viewModel) {
        viewModel.uiCallbacks = object : HomeNetworkViewModelContract.UiCallbacks {
            override fun onAllowed(address: String) = latestOnAllowed(address)
        }
        onDispose { viewModel.uiCallbacks = null }
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.onResumed()
        onPauseOrDispose {}
    }

    SetAppStatusBar(null)
    HomeNetworkContent(uiState, permission::ask, permission::openSettings, onUseAnotherAddress, modifier)
}

@Composable
private fun HomeNetworkContent(
    uiState: HomeNetworkUxState,
    onContinue: () -> Unit,
    onOpenSettings: () -> Unit,
    onUseAnotherAddress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MagnestTheme.colors
    when (uiState) {
        // Only for the moment it takes to read one value: a spinner would just flash.
        HomeNetworkUxState.Loading -> Unit
        HomeNetworkUxState.Explanation -> Message(
            badge = { ScreenBadge(MagnestIcons.Wifi, colors.primary, colors.primaryContainer) },
            title = stringResource(Res.string.connect_home_network_title),
            text = AnnotatedString(stringResource(Res.string.connect_home_network_why)),
            note = stringResource(Res.string.connect_home_network_without),
            modifier = modifier,
        ) {
            MagnestButton(stringResource(Res.string.connect_home_network_continue), onContinue, modifier = Modifier.fillMaxWidth())
        }
        is HomeNetworkUxState.Refused -> Message(
            badge = { ScreenBadge(MagnestIcons.Wifi, colors.warning, colors.warningContainer) },
            title = stringResource(Res.string.connect_home_network_refused_title),
            text = withMonoAddresses(
                stringResource(Res.string.connect_home_network_refused_address, uiState.address),
                listOf(uiState.address),
            ),
            note = stringResource(Res.string.connect_home_network_refused_help),
            modifier = modifier,
        ) {
            MagnestButton(stringResource(Res.string.connect_home_network_settings), onOpenSettings, modifier = Modifier.fillMaxWidth())
            MagnestButton(
                stringResource(Res.string.connect_home_network_other_address),
                onUseAnotherAddress,
                variant = MagnestButtonVariant.Quiet,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Message(
    badge: @Composable () -> Unit,
    title: String,
    text: AnnotatedString,
    note: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
) {
    val colors = MagnestTheme.colors
    val typography = MagnestTheme.typography
    val dimens = MagnestTheme.dimens
    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenEdge, vertical = dimens.spaceXLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.screenEdge),
    ) {
        badge()
        Text(title, style = typography.headlineMedium, color = colors.onBackground, modifier = Modifier.semantics { heading() })
        Text(text, style = typography.bodyMedium, color = colors.textSecondary)
        Text(note, style = typography.bodyMedium, color = colors.textSecondary)
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) { actions() }
    }
}

@ReferenceDevicePreview
@Composable
private fun HomeNetworkExplanationPreview() = MagnestTheme { HomeNetworkContent(HomeNetworkUxState.Explanation, {}, {}, {}) }

@ReferenceDevicePreview
@Composable
private fun HomeNetworkRefusedPreview() = MagnestTheme {
    HomeNetworkContent(HomeNetworkUxState.Refused("192.168.1.20:8080"), {}, {}, {})
}
