package io.projectmagnest.item.ui

import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.projectmagnest.images.ui.LastSeenImage
import io.projectmagnest.item.ui.api.ItemFeatureApi
import io.projectmagnest.item.ui.api.ItemRoutes
import io.projectmagnest.item.ui.screen.ItemScreen
import io.projectmagnest.libui.nav.putResult

/** Attaches the item view to the app's `NavHost`. */
class ItemFeatureImpl : ItemFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(
            route = ItemRoutes.VIEW,
            arguments = listOf(
                navArgument(ItemRoutes.ARG_ID) { type = NavType.StringType },
                optional(ItemRoutes.ARG_IN),
                optional(ItemRoutes.ARG_COLLECTION),
                optional(ItemRoutes.ARG_SECTION),
            ),
        ) { entry ->
            // At every swipe and not on leaving: the system's back gesture does not ask this screen.
            val below = remember(entry) { navController.previousBackStackEntry }
            ItemScreen(
                onBack = { navController.popBackStack(ItemRoutes.VIEW, inclusive = true) },
                onSeen = { below?.savedStateHandle?.putResult(LastSeenImage, it) },
            )
        }
    }

    private fun optional(name: String) = navArgument(name) {
        type = NavType.StringType
        nullable = true
        defaultValue = null
    }
}
