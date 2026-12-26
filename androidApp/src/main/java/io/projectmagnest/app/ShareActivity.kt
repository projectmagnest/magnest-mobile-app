package io.projectmagnest.app

import androidx.lifecycle.Lifecycle
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.IntentCompat

/**
 * Receives images from the share menu and shows the sheet over the app they come from (MOB-IMG-1). What arrives is not trusted: this
 * class only takes the addresses out, `:saving` decides which of them it reads.
 */
class ShareActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val images = intent.sharedImages()
        drawEdgeToEdge()
        setContent {
            (application as App).shared.ShareContent(
                images = images,
                ownIntent = intent.takeIf { it.isFromThisApp() },
                onSaved = ::makeRoom,
                onClose = ::finish,
                onConnect = { openApp(MainActivity.open(this)) },
                onSeeUploads = { openApp(MainActivity.uploads(this)) },
            )
        }
    }

    /**
     * After "Save" only a message is left. The window shrinks to it, so the other app can be used at once where Android lets touches
     * through to it; elsewhere the first touch beside the message closes the window.
     */
    private fun makeRoom() {
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
        window.setGravity(Gravity.BOTTOM)
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_OUTSIDE) return super.onTouchEvent(event)
        // The phone's question about notifications lies on top: its buttons are outside too.
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return false
        finish()
        return true
    }

    private fun openApp(intent: Intent) {
        startActivity(intent)
        finish()
    }
}

/** Only this app can start the entry that is not exported; everybody can put anything into an intent for the exported one. */
private fun Intent.isFromThisApp(): Boolean = component.let { it != null && it.className != ShareActivity::class.java.name }

/** Another app fills the intent, so reading it can fail in any way. */
private fun Intent.sharedImages(): List<String> = try {
    val images = if (action == Intent.ACTION_SEND) {
        listOf(IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java))
    } else {
        IntentCompat.getParcelableArrayListExtra(this, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
    }
    images.filterNotNull().distinct().map(Uri::toString)
} catch (_: RuntimeException) {
    emptyList()
}
