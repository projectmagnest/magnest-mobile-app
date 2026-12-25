package io.projectmagnest.connect.ui

import android.content.ActivityNotFoundException
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** With the activity as context: the tab then belongs to the app's own task and closes when the app comes back to the front. */
@Composable
internal actual fun rememberSignInBrowser(): SignInBrowser {
    val context = LocalContext.current
    val toolbar = MagnestTheme.colors.surface.toArgb()
    return remember(context, toolbar) {
        SignInBrowser { url ->
            val tab = CustomTabsIntent.Builder()
                .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
                .setDefaultColorSchemeParams(CustomTabColorSchemeParams.Builder().setToolbarColor(toolbar).build())
                .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                .build()
            try {
                tab.launchUrl(context, url.toUri())
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
    }
}
