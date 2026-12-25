package io.projectmagnest.connect.ui

import androidx.compose.runtime.Composable

/** Opens the server's sign-in page in a browser tab inside the app, so the app never sees the password. */
internal fun interface SignInBrowser {
    /** `false` when the phone has no browser. */
    fun open(url: String): Boolean
}

@Composable
internal expect fun rememberSignInBrowser(): SignInBrowser
