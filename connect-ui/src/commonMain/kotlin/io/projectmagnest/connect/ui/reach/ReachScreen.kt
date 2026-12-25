package io.projectmagnest.connect.ui.reach

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.connect.domain.AddressPlace
import io.projectmagnest.connect.domain.TriedAddress
import io.projectmagnest.connect.domain.TriedResult
import io.projectmagnest.connectui.resources.Res
import io.projectmagnest.connectui.resources.connect_reach_intro
import io.projectmagnest.connectui.resources.connect_reach_line
import io.projectmagnest.connectui.resources.connect_reach_offline
import io.projectmagnest.connectui.resources.connect_reach_place_home
import io.projectmagnest.connectui.resources.connect_reach_place_internet
import io.projectmagnest.connectui.resources.connect_reach_place_tailscale
import io.projectmagnest.connectui.resources.connect_reach_result_certificate
import io.projectmagnest.connectui.resources.connect_reach_result_no_answer
import io.projectmagnest.connectui.resources.connect_reach_result_no_answer_home
import io.projectmagnest.connectui.resources.connect_reach_result_not_allowed
import io.projectmagnest.connectui.resources.connect_reach_result_other_server
import io.projectmagnest.connectui.resources.connect_reach_result_tailscale_off
import io.projectmagnest.connectui.resources.connect_reach_title
import io.projectmagnest.connectui.resources.connect_reach_try_again
import io.projectmagnest.connectui.resources.connect_reach_turn_on
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** "Server not reached": every address that was tried, and why it did not work (MOB-CONN-7). */
@Composable
fun ReachScreen(onClose: () -> Unit, modifier: Modifier = Modifier, viewModel: ReachViewModel = metroViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val latestOnClose by rememberUpdatedState(onClose)
    DisposableEffect(viewModel) {
        viewModel.uiCallbacks = object : ReachViewModelContract.UiCallbacks {
            override fun close() = latestOnClose()
        }
        onDispose { viewModel.uiCallbacks = null }
    }

    val title = stringResource(Res.string.connect_reach_title)
    SetAppStatusBar(remember(title) { AppStatusBarConfig(title, onBack = { latestOnClose() }) })
    ReachContent(uiState, viewModel::onTryAgain, viewModel::onTurnOnTailscale, modifier)
}

@Composable
private fun ReachContent(uiState: ReachUxState, onTryAgain: () -> Unit, onTurnOnTailscale: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MagnestTheme.colors
    val dimens = MagnestTheme.dimens
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenEdge, vertical = dimens.spaceXLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.screenEdge),
    ) {
        val isOffline = uiState.tried.isEmpty() && !uiState.isChecking
        Text(
            text = stringResource(if (isOffline) Res.string.connect_reach_offline else Res.string.connect_reach_intro),
            style = MagnestTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Column { uiState.tried.forEach { Tried(it) } }
        Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium)) {
            if (uiState.canTurnOnTailscale) {
                MagnestButton(stringResource(Res.string.connect_reach_turn_on), onTurnOnTailscale, modifier = Modifier.fillMaxWidth())
            }
            MagnestButton(
                text = stringResource(Res.string.connect_reach_try_again),
                onClick = onTryAgain,
                modifier = Modifier.fillMaxWidth(),
                variant = if (uiState.canTurnOnTailscale) MagnestButtonVariant.Secondary else MagnestButtonVariant.Primary,
                loading = uiState.isChecking,
            )
        }
    }
}

@Composable
private fun Tried(tried: TriedAddress) {
    val colors = MagnestTheme.colors
    val typography = MagnestTheme.typography
    val dimens = MagnestTheme.dimens
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = dimens.spaceMedium).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(dimens.spaceTiny),
    ) {
        Text(tried.address, style = typography.mono, color = colors.onBackground)
        Text(
            text = stringResource(Res.string.connect_reach_line, tried.place.text(), tried.text()),
            style = typography.bodySmall,
            // Something the user can change stands out from what is only a fact.
            color = if (tried.result == TriedResult.NoAnswer) colors.textSecondary else colors.warning,
        )
    }
    HorizontalDivider(thickness = dimens.borderWidth, color = colors.outline)
}

@Composable
private fun AddressPlace.text() = stringResource(
    when (this) {
        AddressPlace.HomeNetwork -> Res.string.connect_reach_place_home
        AddressPlace.Tailscale -> Res.string.connect_reach_place_tailscale
        AddressPlace.Internet -> Res.string.connect_reach_place_internet
    },
)

@Composable
private fun TriedAddress.text() = stringResource(
    when (result) {
        TriedResult.NoAnswer ->
            if (place ==
                AddressPlace.HomeNetwork
            ) {
                Res.string.connect_reach_result_no_answer_home
            } else {
                Res.string.connect_reach_result_no_answer
            }
        TriedResult.TailscaleOff -> Res.string.connect_reach_result_tailscale_off
        TriedResult.HomeNetworkNotAllowed -> Res.string.connect_reach_result_not_allowed
        TriedResult.OtherServer -> Res.string.connect_reach_result_other_server
        TriedResult.BadCertificate -> Res.string.connect_reach_result_certificate
    },
)

@ReferenceDevicePreview
@Composable
private fun ReachPreview() = MagnestTheme {
    ReachContent(
        ReachUxState(
            tried = listOf(
                TriedAddress("192.168.1.20:8080", AddressPlace.HomeNetwork, TriedResult.NoAnswer),
                TriedAddress("home-server.tail1234.ts.net", AddressPlace.Tailscale, TriedResult.TailscaleOff),
            ),
            canTurnOnTailscale = true,
        ),
        {},
        {},
    )
}
