package io.projectmagnest.library.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.library.ui.api.LibraryFeatureApi
import io.projectmagnest.library.ui.api.LibraryRoutes
import io.projectmagnest.library.ui.screen.LibraryScreen

/** Attaches the library to the app's `NavHost`. @param uploadsRoute the upload queue. */
class LibraryFeatureImpl(private val uploadsRoute: String) : LibraryFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = LibraryRoutes.MAIN) {
            LibraryScreen(onUploads = { navController.navigate(uploadsRoute) { launchSingleTop = true } })
        }
    }
}
