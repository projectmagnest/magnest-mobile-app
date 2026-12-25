package io.projectmagnest.app

import android.content.Context
import android.content.Intent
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
        // Not again after a rotation, or when Android brings the app back.
        if (savedInstanceState == null) follow(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    /** Any app can send this. It only opens a screen. */
    private fun follow(intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_UPLOADS, false)) (application as App).shared.openUploads()
    }

    companion object {
        private const val EXTRA_UPLOADS = "uploads"

        /**
         * Opens the app from outside of its own task. It equals the launcher's intent, which decides whether a later tap on the app's icon
         * finds this task or puts a second copy of the activity on top of it. Extras do not count for that.
         */
        fun open(context: Context): Intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        /** Opens the app with the upload queue. */
        fun uploads(context: Context): Intent = open(context).putExtra(EXTRA_UPLOADS, true)
    }
}
