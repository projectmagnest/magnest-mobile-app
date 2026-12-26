package io.projectmagnest.collections.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.collections.ui.api.CollectionsFeatureApi
import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.collections.ui.screen.CollectionsScreen

/**
 * Attaches the collections destinations to the app's `NavHost`. All navigation of this feature lives here:
 * screens get plain lambdas, ViewModels never see the `NavController`.
 *
 * Routes into a **sibling** feature arrive as constructor parameters supplied by the host (a compile
 * dependency between two `:x-ui` modules would break the module rules). Each defaults to `null` so this feature
 * still builds and runs on its own; a `null` route leaves its action inert. Example:
 * `class CollectionsFeatureImpl(private val detailsRoute: ((id: String) -> String)? = null)`.
 *
 * Destinations name no transitions: the host sets the app's one motion on its `NavHost`.
 */
class CollectionsFeatureImpl : CollectionsFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = CollectionsRoutes.MAIN) {
            CollectionsScreen(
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
