package io.projectmagnest.libui.nav

import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.navOptions

/**
 * Makes [route] the only screen: everything below it is removed, so Back leaves the app instead of returning to a launch
 * screen, a finished flow or a signed-out session.
 */
fun NavController.navigateAsRoot(route: String) = navigate(route, rootNavOptions(graph.id))

/** Pops up to the **graph** and not to its start destination, which may already be gone after an earlier re-root. */
internal fun rootNavOptions(graphId: Int): NavOptions = navOptions {
    popUpTo(graphId) { inclusive = true }
    launchSingleTop = true
}
