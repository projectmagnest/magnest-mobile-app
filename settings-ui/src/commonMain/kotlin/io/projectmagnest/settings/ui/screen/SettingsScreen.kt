package io.projectmagnest.settings.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.MagnestButton
import io.projectmagnest.libui.ui.compose.uikit.MagnestButtonVariant
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.settingsui.resources.Res
import io.projectmagnest.settingsui.resources.settings_server
import io.projectmagnest.settingsui.resources.settings_sign_out
import io.projectmagnest.settingsui.resources.settings_title
import io.projectmagnest.settingsui.resources.settings_user

@Composable
fun SettingsScreen(modifier: Modifier = Modifier, viewModel: SettingsViewModel = metroViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val title = stringResource(Res.string.settings_title)
    SetAppStatusBar(remember(title) { AppStatusBarConfig(title) })
    SettingsContent(uiState, viewModel::onSignOut, modifier)
}

@Composable
private fun SettingsContent(uiState: SettingsUxState, onSignOut: () -> Unit, modifier: Modifier = Modifier) {
    val dimens = MagnestTheme.dimens
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(dimens.screenEdge),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceLarge),
    ) {
        Fact(stringResource(Res.string.settings_server), uiState.server)
        Fact(stringResource(Res.string.settings_user), uiState.userName)
        MagnestButton(
            text = stringResource(Res.string.settings_sign_out),
            onClick = onSignOut,
            variant = MagnestButtonVariant.Secondary,
            loading = uiState.isSigningOut,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceTiny)) {
        Text(label, style = MagnestTheme.typography.bodySmall, color = MagnestTheme.colors.textSecondary)
        Text(value, style = MagnestTheme.typography.bodyLarge, color = MagnestTheme.colors.onBackground)
    }
}

@ReferenceDevicePreview
@Composable
private fun SettingsPreview() = MagnestTheme { SettingsContent(SettingsUxState("192.168.1.20", "Alex"), {}) }
