package io.projectmagnest.connect.domain

/** How the Android app introduces itself to the server (CORE-AUTH-13). The server accepts exactly these values. */
internal object AppClient {
    const val ID = "magnest-android"
    const val PLATFORM = "android"
    const val REDIRECT_URI = "io.projectmagnest.android:/connected"
    const val SCOPES = "images:write library:read library:write"
}
