package io.projectmagnest.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A screen that something outside of the app's navigation asks for: the message after saving, a notification. It waits until the
 * library is there, so the launch screen and the sign-in come first, and "back" leads into the app.
 */
@Inject
@SingleIn(AppScope::class)
internal class EntryRequests {
    private val mRoute = MutableStateFlow<String?>(null)
    val route: StateFlow<String?> = mRoute.asStateFlow()

    /** @param route without arguments. The latest one counts. */
    fun open(route: String) {
        mRoute.value = route
    }

    fun onOpened() {
        mRoute.value = null
    }
}

@Composable
internal fun FollowEntryRequests(requests: EntryRequests, navController: NavHostController) {
    val route by requests.route.collectAsStateWithLifecycle()
    val entry by navController.currentBackStackEntryAsState()
    LaunchedEffect(route, entry) {
        val wanted = route ?: return@LaunchedEffect
        val current = entry?.destination ?: return@LaunchedEffect
        if (current.route == wanted) {
            requests.onOpened()
        } else if (navController.holds(CONTENT_ROUTE)) {
            requests.onOpened()
            navController.navigate(wanted) { launchSingleTop = true }
        }
    }
}

/** The library is the root for everybody who is connected, and not there before. */
private fun NavHostController.holds(route: String): Boolean = try {
    getBackStackEntry(route)
    true
} catch (_: IllegalArgumentException) {
    false
}
