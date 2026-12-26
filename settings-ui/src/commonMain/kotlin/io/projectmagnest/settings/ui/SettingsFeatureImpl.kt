package io.projectmagnest.settings.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.settings.ui.api.SettingsFeatureApi
import io.projectmagnest.settings.ui.api.SettingsRoutes
import io.projectmagnest.settings.ui.screen.SettingsScreen

/**
 * Attaches the settings to the app's `NavHost`. They are one of the app's main parts.
 *
 * @param homeNetworkRoute the page that asks for access to the home network, for the address that needs it. It leads back by itself.
 * @param uploadsRoute the upload queue.
 */
class SettingsFeatureImpl(
    private val homeNetworkRoute: (address: String) -> String,
    private val uploadsRoute: String,
) : SettingsFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        val askForHomeNetwork = { address: String -> navController.navigate(homeNetworkRoute(address)) }
        val openUploads = { navController.navigate(uploadsRoute) { launchSingleTop = true } }
        navGraphBuilder.composable(route = SettingsRoutes.MAIN) {
            SettingsScreen(onHomeNetworkNeeded = askForHomeNetwork, onUploads = openUploads)
        }
        navGraphBuilder.composable(route = SettingsRoutes.ADD_ADDRESS) {
            SettingsScreen(
                onHomeNetworkNeeded = askForHomeNetwork,
                onUploads = openUploads,
                onBack = navController::closeAddAddress,
                startsAdding = true,
                onAddingDone = navController::closeAddAddress,
            )
        }
    }
}

private fun NavHostController.closeAddAddress() {
    popBackStack(SettingsRoutes.ADD_ADDRESS, inclusive = true)
}
