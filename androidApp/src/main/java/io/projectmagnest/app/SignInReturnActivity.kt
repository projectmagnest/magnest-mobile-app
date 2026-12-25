package io.projectmagnest.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Where the browser comes back to after signing in (`io.projectmagnest.android:/connected`). It has no screen: it hands the answer over and
 * brings the app to the front, which closes the browser tab above it.
 *
 * It is not [MainActivity] itself, because that would need the launch mode `singleTask`: opening the app from the launcher would then
 * close the tab while the user fetches a password from another app.
 */
class SignInReturnActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.dataString?.let((application as App).shared::onSignInReturn)
        startActivity(
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }
}
