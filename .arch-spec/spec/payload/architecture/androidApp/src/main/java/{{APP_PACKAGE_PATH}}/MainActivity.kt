package {{APP_PACKAGE}}

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import {{ROOT_PACKAGE}}.libui.ui.theme.{{THEME_PREFIX}}ThemeMode

/** The single activity: edge-to-edge window and the shared UI. Screens are destinations, not activities. */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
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
        val bars = when ({{THEME_PREFIX}}ThemeMode.current) {
            {{THEME_PREFIX}}ThemeMode.LightOnly -> SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            {{THEME_PREFIX}}ThemeMode.DarkOnly -> SystemBarStyle.dark(Color.TRANSPARENT)
            {{THEME_PREFIX}}ThemeMode.LightDark -> return enableEdgeToEdge()
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }
}
