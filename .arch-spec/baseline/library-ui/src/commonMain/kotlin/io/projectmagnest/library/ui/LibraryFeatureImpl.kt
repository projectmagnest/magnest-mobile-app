package io.projectmagnest.library.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.library.ui.api.LibraryFeatureApi
import io.projectmagnest.library.ui.api.LibraryRoutes
import io.projectmagnest.library.ui.screen.LibraryScreen

/**
 * Attaches the library destinations to the app's `NavHost`. All navigation of this feature lives here:
 * screens get plain lambdas, ViewModels never see the `NavController`.
 *
 * Routes into a **sibling** feature arrive as constructor parameters supplied by the host (a compile
 * dependency between two `:x-ui` modules would break the module rules). Each defaults to `null` so this feature
 * still builds and runs on its own; a `null` route leaves its action inert. Example:
 * `class LibraryFeatureImpl(private val detailsRoute: ((id: String) -> String)? = null)`.
 *
 * Destinations name no transitions: the host sets the app's one motion on its `NavHost`.
 */
class LibraryFeatureImpl : LibraryFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = LibraryRoutes.MAIN) {
            LibraryScreen(
                // Only offer "back" when there is somewhere to go: the start destination has nothing below it.
                onBack = if (navController.previousBackStackEntry != null) {
                    { navController.popBackStack() }
                } else {
                    null
                },
            )
        }
    }
}
