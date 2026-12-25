package io.projectmagnest.connect.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import dev.zacsweers.metrox.viewmodel.metroViewModel
import io.projectmagnest.connect.ui.api.ConnectFeatureApi
import io.projectmagnest.connect.ui.api.ConnectRoutes
import io.projectmagnest.connect.ui.connected.ConnectedScreen
import io.projectmagnest.connect.ui.homenetwork.HomeNetworkScreen
import io.projectmagnest.connect.ui.launch.LaunchScreen
import io.projectmagnest.connect.ui.reach.ReachScreen
import io.projectmagnest.connect.ui.screen.ConnectScreen
import io.projectmagnest.connect.ui.screen.ConnectViewModel
import io.projectmagnest.libui.nav.ConsumeNavResult
import io.projectmagnest.libui.nav.NavResultKey
import io.projectmagnest.libui.nav.navigateAsRoot
import io.projectmagnest.libui.nav.popBackStackWithResult

/** The home network was allowed; the value is the address that needed it. */
private val HomeNetworkAllowed = NavResultKey<String>("home-network-allowed")

/**
 * Attaches the connect destinations to the app's `NavHost`.
 *
 * @param contentRoute where "Open my library" and the launch screen lead.
 * @param addAddressRoute where another address is added; without it the hint offers no such button.
 */
class ConnectFeatureImpl(
    private val contentRoute: String? = null,
    private val addAddressRoute: String? = null,
) : ConnectFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = ConnectRoutes.LAUNCH) {
            LaunchScreen(
                onOpenContent = { contentRoute?.let(navController::navigateAsRoot) },
                onOpenConnect = { navController.navigateAsRoot(ConnectRoutes.MAIN) },
            )
        }
        navGraphBuilder.composable(route = ConnectRoutes.MAIN) { entry -> Connect(entry, navController) }
        navGraphBuilder.composable(route = ConnectRoutes.SIGN_IN_AGAIN) { entry -> Connect(entry, navController, startsAtOnce = true) }
        navGraphBuilder.composable(route = ConnectRoutes.HOME_NETWORK) {
            HomeNetworkScreen(
                onAllowed = { address -> navController.popBackStackWithResult(HomeNetworkAllowed, address) },
                onUseAnotherAddress = { navController.leaveForAnotherAddress() },
            )
        }
        navGraphBuilder.composable(route = ConnectRoutes.REACH) { ReachScreen(onClose = { navController.popBackStack() }) }
        navGraphBuilder.composable(route = ConnectRoutes.CONNECTED) {
            ConnectedScreen(
                onOpenContent = { contentRoute?.let(navController::navigateAsRoot) },
                onAddAddress = addAddressRoute?.let { route -> { navController.navigate(route) } },
            )
        }
    }

    /** Back to where the address is typed. From the message above the library there is no such place yet. */
    private fun NavHostController.leaveForAnotherAddress() {
        val comesFromContent = previousBackStackEntry?.destination?.route == contentRoute
        if (addAddressRoute == null || !comesFromContent) {
            popBackStack()
        } else {
            navigate(addAddressRoute) { popUpTo(ConnectRoutes.HOME_NETWORK) { inclusive = true } }
        }
    }
}

@Composable
private fun Connect(entry: NavBackStackEntry, navController: NavHostController, startsAtOnce: Boolean = false) {
    val viewModel: ConnectViewModel = metroViewModel()
    entry.ConsumeNavResult(HomeNetworkAllowed, viewModel::onHomeNetworkAllowed)
    ConnectScreen(
        onConnected = { navController.navigateAsRoot(ConnectRoutes.CONNECTED) },
        onHomeNetworkNeeded = { address -> navController.navigate(ConnectRoutes.homeNetwork(address)) },
        startsAtOnce = startsAtOnce,
        viewModel = viewModel,
    )
}
