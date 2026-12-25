package io.projectmagnest.connect.ui.homenetwork

import androidx.compose.runtime.Composable

/** Never needed: iOS asks by itself, so the screen that uses this does not open there. */
@Composable
internal actual fun rememberHomeNetworkPermission(onAnswered: () -> Unit): HomeNetworkPermission = object : HomeNetworkPermission {
    override fun ask() = onAnswered()
    override fun openSettings() = Unit
}
