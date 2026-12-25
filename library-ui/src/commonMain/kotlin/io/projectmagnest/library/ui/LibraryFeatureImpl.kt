package io.projectmagnest.library.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.library.ui.api.LibraryFeatureApi
import io.projectmagnest.library.ui.api.LibraryRoutes
import io.projectmagnest.library.ui.screen.LibraryScreen

/** Attaches the library to the app's `NavHost`. It is one of the app's main parts, so it leads nowhere by itself yet. */
class LibraryFeatureImpl : LibraryFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = LibraryRoutes.MAIN) { LibraryScreen() }
    }
}
