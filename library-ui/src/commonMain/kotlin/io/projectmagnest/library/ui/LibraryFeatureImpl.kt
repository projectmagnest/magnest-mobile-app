package io.projectmagnest.library.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.library.ui.api.LibraryFeatureApi
import io.projectmagnest.library.ui.api.LibraryRoutes
import io.projectmagnest.library.ui.screen.LibraryScreen

/**
 * Attaches the library to the app's `NavHost`.
 *
 * @param uploadsRoute the upload queue.
 * @param rememberAddImages lets the user pick images of the phone and opens the sheet for them; `null` where that does not exist yet.
 */
class LibraryFeatureImpl(
    private val uploadsRoute: String,
    private val rememberAddImages: @Composable () -> (() -> Unit)?,
) : LibraryFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = LibraryRoutes.MAIN) {
            LibraryScreen(
                onUploads = { navController.navigate(uploadsRoute) { launchSingleTop = true } },
                onAddImages = rememberAddImages(),
            )
        }
    }
}
