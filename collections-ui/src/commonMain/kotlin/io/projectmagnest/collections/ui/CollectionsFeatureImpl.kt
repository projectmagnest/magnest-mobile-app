package io.projectmagnest.collections.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.collections.ui.api.CollectionsFeatureApi
import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.collections.ui.screen.CollectionsScreen

/** Attaches the collections to the app's `NavHost`. */
class CollectionsFeatureImpl : CollectionsFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = CollectionsRoutes.MAIN) { CollectionsScreen() }
    }
}
