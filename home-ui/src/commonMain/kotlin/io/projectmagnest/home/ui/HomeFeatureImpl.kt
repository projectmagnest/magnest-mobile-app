package io.projectmagnest.home.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.home.ui.api.HomeFeatureApi
import io.projectmagnest.home.ui.api.HomeRoutes
import io.projectmagnest.home.ui.screen.HomeScreen

/** Attaches Home to the app's `NavHost`. It is one of the app's main parts, so it has no way back of its own. */
class HomeFeatureImpl : HomeFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = HomeRoutes.MAIN) { HomeScreen() }
    }
}
