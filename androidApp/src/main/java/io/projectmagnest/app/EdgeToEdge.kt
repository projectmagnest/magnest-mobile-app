package io.projectmagnest.app

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import io.projectmagnest.libui.ui.theme.MagnestThemeMode

/**
 * A single-theme app fixes the colour of the system-bar icons: the default style takes it from the **system** dark
 * setting, which draws white icons over a light-only app on a device in dark mode, and dark ones over a dark-only app.
 */
internal fun ComponentActivity.drawEdgeToEdge() {
    val bars = when (MagnestThemeMode.current) {
        MagnestThemeMode.LightOnly -> SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        MagnestThemeMode.DarkOnly -> SystemBarStyle.dark(Color.TRANSPARENT)
        MagnestThemeMode.LightDark -> return enableEdgeToEdge()
    }
    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
}
