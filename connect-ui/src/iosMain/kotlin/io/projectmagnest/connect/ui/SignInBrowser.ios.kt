package io.projectmagnest.connect.ui

import androidx.compose.runtime.Composable

/** Not available yet on iOS. */
@Composable
internal actual fun rememberSignInBrowser(): SignInBrowser = SignInBrowser { false }
