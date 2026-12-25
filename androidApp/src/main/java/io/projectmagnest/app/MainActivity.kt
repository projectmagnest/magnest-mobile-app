package io.projectmagnest.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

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
}
