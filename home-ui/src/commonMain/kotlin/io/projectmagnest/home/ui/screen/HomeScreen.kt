package io.projectmagnest.home.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.homeui.resources.Res
import io.projectmagnest.homeui.resources.home_construction_message
import io.projectmagnest.homeui.resources.home_construction_title
import io.projectmagnest.homeui.resources.home_title
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.MagnestEmptyMessage
import io.projectmagnest.libui.ui.preview.ReferenceDevicePreview
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** Only says that Home is not built yet (MOB-LIB-17). It has nothing to load and nothing to tap, so it has no ViewModel. */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    SetAppStatusBar(AppStatusBarConfig(stringResource(Res.string.home_title)))
    HomeContent(modifier)
}

@Composable
private fun HomeContent(modifier: Modifier = Modifier) = MagnestEmptyMessage(
    title = stringResource(Res.string.home_construction_title),
    message = stringResource(Res.string.home_construction_message),
    modifier = modifier,
)

@ReferenceDevicePreview
@Composable
private fun HomePreview() = MagnestTheme { HomeContent() }
