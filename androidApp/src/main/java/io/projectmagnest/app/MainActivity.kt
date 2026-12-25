package io.projectmagnest.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.projectmagnest.libui.ui.theme.MagnestThemeMode

/** The single activity: edge-to-edge window and the shared UI. Screens are destinations, not activities. */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before anything else: it switches from the theme of Android's splash to the one of the app.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val shared = (application as App).shared
        shared.observeActivity(lifecycle)
        drawEdgeToEdge()
        setContent { shared.Content() }
    }

    /**
     * A single-theme app fixes the colour of the system-bar icons: the default style takes it from the **system** dark
     * setting, which draws white icons over a light-only app on a device in dark mode, and dark ones over a dark-only app.
     */
    private fun drawEdgeToEdge() {
        val bars = when (MagnestThemeMode.current) {
            MagnestThemeMode.LightOnly -> SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            MagnestThemeMode.DarkOnly -> SystemBarStyle.dark(Color.TRANSPARENT)
            MagnestThemeMode.LightDark -> return enableEdgeToEdge()
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }
}
