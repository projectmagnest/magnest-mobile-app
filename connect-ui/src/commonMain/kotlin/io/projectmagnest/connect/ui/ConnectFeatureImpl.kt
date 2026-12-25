package io.projectmagnest.connect.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.connect.ui.api.ConnectFeatureApi
import io.projectmagnest.connect.ui.api.ConnectRoutes
import io.projectmagnest.connect.ui.connected.ConnectedScreen
import io.projectmagnest.connect.ui.screen.ConnectScreen
import io.projectmagnest.libui.nav.navigateAsRoot

/**
 * Attaches the connect destinations to the app's `NavHost`.
 *
 * @param contentRoute where "Open my library" leads.
 * @param addAddressRoute where another address is added; without it the hint offers no such button.
 */
class ConnectFeatureImpl(
    private val contentRoute: String? = null,
    private val addAddressRoute: String? = null,
) : ConnectFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = ConnectRoutes.MAIN) {
            ConnectScreen(onConnected = { navController.navigateAsRoot(ConnectRoutes.CONNECTED) })
        }
        navGraphBuilder.composable(route = ConnectRoutes.CONNECTED) {
            ConnectedScreen(
                onOpenContent = { contentRoute?.let(navController::navigateAsRoot) },
                onAddAddress = addAddressRoute?.let { route -> { navController.navigate(route) } },
            )
        }
    }
}
