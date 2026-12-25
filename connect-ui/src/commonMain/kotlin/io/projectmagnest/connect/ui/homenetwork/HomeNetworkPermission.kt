package io.projectmagnest.connect.ui.homenetwork

import androidx.compose.runtime.Composable

/** The phone's own dialogs around the access to the home network. */
internal interface HomeNetworkPermission {
    /** Shows the phone's question. */
    fun ask()

    /** The page of the phone's settings where the user can change the answer. */
    fun openSettings()
}

/** @param onAnswered the question was answered; the answer itself is read from the phone. */
@Composable
internal expect fun rememberHomeNetworkPermission(onAnswered: () -> Unit): HomeNetworkPermission
