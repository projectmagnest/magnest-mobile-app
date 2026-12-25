package io.projectmagnest.connect.ui.connected

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.connectui.resources.Res
import io.projectmagnest.connectui.resources.connect_connected_address
import io.projectmagnest.connectui.resources.connect_connected_server
import io.projectmagnest.connectui.resources.connect_connected_title
import io.projectmagnest.connectui.resources.connect_connected_user
import io.projectmagnest.connectui.resources.connect_hint_add
import io.projectmagnest.connectui.resources.connect_hint_home
import io.projectmagnest.connectui.resources.connect_hint_later
import io.projectmagnest.connectui.resources.connect_open_library
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerAction
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

private val BadgeSize = 72.dp
private val BadgeIconSize = 34.dp

/** Which server and user the app is now connected to (MOB-CONN-1), with the hint about home addresses (MOB-CONN-5). */
@Composable
fun ConnectedScreen(
    onOpenContent: () -> Unit,
    onAddAddress: (() -> Unit)?,
    modifier: Modifier = Modifier,
    viewModel: ConnectedViewModel = metroViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SetAppStatusBar(null)
    ConnectedContent(uiState, onOpenContent, onAddAddress, viewModel::onHintDismissed, modifier)
}

@Composable
private fun ConnectedContent(
    uiState: ConnectedUxState,
    onOpenContent: () -> Unit,
    onAddAddress: (() -> Unit)?,
    onHintDismissed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MagnestTheme.colors
    val dimens = MagnestTheme.dimens
    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenEdge, vertical = dimens.spaceXLarge),
        verticalArrangement = Arrangement.spacedBy(dimens.screenEdge),
    ) {
        Box(Modifier.size(BadgeSize).background(colors.successContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(MagnestIcons.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(BadgeIconSize))
        }
        Text(
            stringResource(Res.string.connect_connected_title),
            style = MagnestTheme.typography.headlineMedium,
            color = colors.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        val shape = RoundedCornerShape(dimens.radiusLarge)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background, shape)
                .border(dimens.borderWidth, colors.outline, shape)
                .padding(dimens.spaceRegular),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
        ) {
            Fact(stringResource(Res.string.connect_connected_server), uiState.server)
            Fact(stringResource(Res.string.connect_connected_user), uiState.userName)
            Fact(stringResource(Res.string.connect_connected_address), uiState.address)
        }
        if (uiState.showsHomeHint) {
            MagnestInlineBanner(
                InlineBannerData(
                    message = stringResource(Res.string.connect_hint_home),
                    icon = MagnestIcons.Info,
                    primary = onAddAddress?.let { InlineBannerAction(stringResource(Res.string.connect_hint_add), it) },
                    secondary = InlineBannerAction(stringResource(Res.string.connect_hint_later), onHintDismissed),
                    primaryIsFilled = false,
                ),
                asCard = true,
            )
        }
        Spacer(Modifier.weight(1f))
        MagnestButton(stringResource(Res.string.connect_open_library), onOpenContent, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Fact(name: String, value: String) = Row(horizontalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceMedium)) {
    Text(name, style = MagnestTheme.typography.bodyLarge, color = MagnestTheme.colors.textSecondary)
    Text(
        value,
        style = MagnestTheme.typography.labelLarge,
        color = MagnestTheme.colors.onSurface,
        textAlign = TextAlign.End,
        modifier = Modifier.weight(1f),
    )
}

@ReferenceDevicePreview
@Composable
private fun ConnectedPreview() = MagnestTheme {
    ConnectedContent(ConnectedUxState("192.168.1.20", "Alex", "192.168.1.20:8080", showsHomeHint = true), {}, {}, {})
}

@ReferenceDevicePreview
@Composable
private fun ConnectedAnywherePreview() = MagnestTheme {
    ConnectedContent(ConnectedUxState("magnest.example.com", "Alex", "magnest.example.com"), {}, null, {})
}
