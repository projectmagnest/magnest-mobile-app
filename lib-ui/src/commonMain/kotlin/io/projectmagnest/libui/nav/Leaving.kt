package io.projectmagnest.libui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavHostController

/**
 * Calls [onLeft] as soon as another destination than [entry] is on top. Not on rotation and not when the app goes to the background, which
 * is what the lifecycle of the entry cannot tell apart.
 */
@Composable
fun NavHostController.OnLeaving(entry: NavBackStackEntry, onLeft: () -> Unit) {
    val currentOnLeft by rememberUpdatedState(onLeft)
    DisposableEffect(this, entry) {
        val listener = NavController.OnDestinationChangedListener { controller, _, _ ->
            if (controller.currentBackStackEntry?.id != entry.id) currentOnLeft()
        }
        addOnDestinationChangedListener(listener)
        onDispose { removeOnDestinationChangedListener(listener) }
    }
}
