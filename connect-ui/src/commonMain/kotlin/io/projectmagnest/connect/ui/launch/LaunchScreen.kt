package io.projectmagnest.connect.ui.launch

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.connect.domain.LaunchStatus
import io.projectmagnest.connectui.resources.Res
import io.projectmagnest.connectui.resources.connect_artwork_nest
import io.projectmagnest.connectui.resources.connect_launch_artwork
import io.projectmagnest.connectui.resources.connect_launch_artwork_description
import io.projectmagnest.connectui.resources.connect_launch_connecting
import io.projectmagnest.connectui.resources.connect_launch_ready
import io.projectmagnest.libui.ui.compose.statusbar.SetFullBleed
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.compose.uikit.MagnestLogo
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** Geometry of this one branded screen (DS-19): the artwork fades into the background behind the text. */
private val FadeHeight = 120.dp
private const val FADE_ALPHA = 0.92f
private const val FADE_SOLID_FROM = 0.55f

/** The girl's face stays visible on a tall screen: 30 % from the top, as in the mockup. */
private val ArtworkFocus = BiasAlignment(horizontalBias = 0f, verticalBias = -0.4f)

/** The release artwork while the app gets ready (MOB-CONN-12). It comes with the app, never from the server. */
@Composable
fun LaunchScreen(
    onOpenContent: () -> Unit,
    onOpenConnect: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LaunchViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val latestOnOpenContent by rememberUpdatedState(onOpenContent)
    val latestOnOpenConnect by rememberUpdatedState(onOpenConnect)
    DisposableEffect(viewModel) {
        viewModel.uiCallbacks = object : LaunchViewModelContract.UiCallbacks {
            override fun openContent() = latestOnOpenContent()
            override fun openConnect() = latestOnOpenConnect()
        }
        onDispose { viewModel.uiCallbacks = null }
    }
    LaunchedEffect(viewModel) { viewModel.onShown() }

    SetFullBleed()
    LaunchContent(uiState, modifier)
}

@Composable
private fun LaunchContent(uiState: LaunchUxState, modifier: Modifier = Modifier) {
    val colors = MagnestTheme.colors
    val typography = MagnestTheme.typography
    val dimens = MagnestTheme.dimens
    Box(modifier.fillMaxSize().background(colors.background)) {
        Image(
            painter = painterResource(Res.drawable.connect_artwork_nest),
            contentDescription = stringResource(Res.string.connect_launch_artwork_description),
            modifier = Modifier.fillMaxSize(),
            alignment = ArtworkFocus,
            contentScale = ContentScale.Crop,
        )
        val solid = colors.background.copy(alpha = FADE_ALPHA)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(0f to colors.background.copy(alpha = 0f), FADE_SOLID_FROM to solid, 1f to solid))
                .navigationBarsPadding()
                .padding(start = dimens.spaceLarge, top = FadeHeight, end = dimens.spaceLarge, bottom = dimens.spaceXLarge),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dimens.spaceRegular),
        ) {
            MagnestLogo()
            Row(
                // The text comes a moment later: nothing may move then.
                modifier = Modifier.heightIn(min = dimens.iconSize).semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                },
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                uiState.status.text()?.let { status ->
                    MagnestLoader(color = colors.primary, diameter = dimens.iconSizeSmall)
                    Text(status, style = typography.bodyMedium, color = colors.textSecondary)
                }
            }
            Text(stringResource(Res.string.connect_launch_artwork), style = typography.labelSmall, color = colors.textSecondary)
        }
    }
}

@Composable
private fun LaunchStatus.text(): String? = when (this) {
    LaunchStatus.Unknown -> null
    LaunchStatus.GettingReady -> stringResource(Res.string.connect_launch_ready)
    is LaunchStatus.Connecting -> stringResource(Res.string.connect_launch_connecting, host)
}

@ReferenceDevicePreview
@Composable
private fun LaunchPreview() = MagnestTheme { LaunchContent(LaunchUxState(LaunchStatus.Connecting("192.168.1.20"))) }

@ReferenceDevicePreview
@Composable
private fun LaunchFirstStartPreview() = MagnestTheme { LaunchContent(LaunchUxState(LaunchStatus.GettingReady)) }
