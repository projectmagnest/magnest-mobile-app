package io.projectmagnest.collections.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.projectmagnest.collections.ui.api.CollectionsFeatureApi
import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.collections.ui.collection.CollectionScreen
import io.projectmagnest.collections.ui.screen.CollectionsScreen

/**
 * Attaches the collections to the app's `NavHost`.
 *
 * @param rememberAddImages lets the user pick images of the phone and opens the sheet for them with a collection chosen, given by its id
 *   (`null` for Unsorted) and name; `null` where that does not exist yet.
 */
class CollectionsFeatureImpl(
    private val rememberAddImages: @Composable (id: String?, name: String?) -> (() -> Unit)?,
) : CollectionsFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        val onBack: () -> Unit = { navController.popBackStack(CollectionsRoutes.MAIN, inclusive = false) }
        navGraphBuilder.composable(route = CollectionsRoutes.MAIN) {
            CollectionsScreen(
                onOpen = { id ->
                    navController.navigate(if (id == null) CollectionsRoutes.UNSORTED else CollectionsRoutes.collection(id)) {
                        launchSingleTop = true
                    }
                },
            )
        }
        navGraphBuilder.composable(route = CollectionsRoutes.UNSORTED) { CollectionScreen(onBack, rememberAddImages) }
        navGraphBuilder.composable(
            route = CollectionsRoutes.COLLECTION,
            arguments = listOf(navArgument(CollectionsRoutes.ARG_ID) { type = NavType.StringType }),
        ) { CollectionScreen(onBack, rememberAddImages) }
    }
}
