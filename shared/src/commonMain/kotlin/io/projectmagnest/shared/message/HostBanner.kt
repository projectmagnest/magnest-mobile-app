package io.projectmagnest.shared.message

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import dev.zacsweers.metro.Inject
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.connect.ui.api.ConnectRoutes
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerAction
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerData
import io.projectmagnest.libui.ui.compose.uikit.InlineBannerStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestInlineBanner
import io.projectmagnest.server.ServerManager
import io.projectmagnest.server.Tailscale
import io.projectmagnest.shared.resources.Res
import io.projectmagnest.shared.resources.message_connected_again
import io.projectmagnest.shared.resources.message_details
import io.projectmagnest.shared.resources.message_tailscale_get
import io.projectmagnest.shared.resources.message_tailscale_missing
import io.projectmagnest.shared.resources.message_tailscale_needs_user
import io.projectmagnest.shared.resources.message_tailscale_needs_user_title
import io.projectmagnest.shared.resources.message_tailscale_off
import io.projectmagnest.shared.resources.message_tailscale_off_title
import io.projectmagnest.shared.resources.message_tailscale_open
import io.projectmagnest.shared.resources.message_tailscale_turn_on
import io.projectmagnest.shared.resources.message_tailscale_waiting
import io.projectmagnest.shared.resources.message_home_network
import io.projectmagnest.shared.resources.message_home_network_action
import io.projectmagnest.shared.resources.message_home_network_title
import io.projectmagnest.shared.resources.message_not_reached
import io.projectmagnest.shared.resources.message_not_reached_title
import io.projectmagnest.shared.resources.message_offline
import io.projectmagnest.shared.resources.message_offline_title
import io.projectmagnest.shared.resources.message_sign_in
import io.projectmagnest.shared.resources.message_sign_in_action
import io.projectmagnest.shared.resources.message_sign_in_title
import io.projectmagnest.shared.resources.message_try_again

/** Draws the current [HostMessage] between the app bar and the content, which it pushes down (UI-26). */
@Inject
internal class HostBanner(
    private val messages: HostMessages,
    private val servers: ServerManager,
    private val tailscale: Tailscale,
) {

    @Composable
    fun Show(navController: NavHostController) {
        val message by messages.current.collectAsStateWithLifecycle()
        message?.let { MagnestInlineBanner(it.toBanner(navController)) }
    }

    @Composable
    private fun HostMessage.toBanner(navController: NavHostController): InlineBannerData = when (this) {
        HostMessage.Offline -> InlineBannerData(
            title = stringResource(Res.string.message_offline_title),
            message = stringResource(Res.string.message_offline),
            icon = MagnestIcons.AlertTriangle,
        )
        HostMessage.ServerNotReached -> InlineBannerData(
            title = stringResource(Res.string.message_not_reached_title),
            message = stringResource(Res.string.message_not_reached),
            icon = MagnestIcons.AlertTriangle,
            primary = InlineBannerAction(stringResource(Res.string.message_try_again), servers::tryAgain),
            secondary = details(navController),
        )
        HostMessage.TailscaleOff -> InlineBannerData(
            title = stringResource(Res.string.message_tailscale_off_title),
            message = stringResource(Res.string.message_tailscale_off),
            icon = MagnestIcons.Shield,
            primary = InlineBannerAction(stringResource(Res.string.message_tailscale_turn_on), tailscale::turnOn),
            secondary = details(navController),
        )
        HostMessage.TailscaleWaiting -> InlineBannerData(
            message = stringResource(Res.string.message_tailscale_waiting),
            icon = null,
            style = InlineBannerStyle.Info,
        )
        HostMessage.TailscaleNeedsUser -> InlineBannerData(
            title = stringResource(Res.string.message_tailscale_needs_user_title),
            message = stringResource(Res.string.message_tailscale_needs_user),
            icon = MagnestIcons.Shield,
            primary = InlineBannerAction(stringResource(Res.string.message_tailscale_open), tailscale::open),
        )
        HostMessage.TailscaleMissing -> InlineBannerData(
            message = stringResource(Res.string.message_tailscale_missing),
            icon = MagnestIcons.Shield,
            primary = InlineBannerAction(stringResource(Res.string.message_tailscale_get), tailscale::get),
            secondary = details(navController),
            primaryIsFilled = false,
        )
        is HostMessage.HomeNetworkNeeded -> InlineBannerData(
            title = stringResource(Res.string.message_home_network_title),
            message = stringResource(Res.string.message_home_network),
            icon = MagnestIcons.Wifi,
            primary = InlineBannerAction(stringResource(Res.string.message_home_network_action)) {
                navController.openOnce(ConnectRoutes.homeNetwork(address))
            },
            secondary = details(navController),
        )
        HostMessage.ConnectedAgain -> InlineBannerData(
            message = stringResource(Res.string.message_connected_again),
            icon = MagnestIcons.CheckCircle,
            style = InlineBannerStyle.Success,
        )
        HostMessage.SignInAgain -> InlineBannerData(
            title = stringResource(Res.string.message_sign_in_title),
            message = stringResource(Res.string.message_sign_in),
            icon = MagnestIcons.Lock,
            primary = InlineBannerAction(stringResource(Res.string.message_sign_in_action)) {
                navController.openOnce(ConnectRoutes.SIGN_IN_AGAIN)
            },
        )
    }

    @Composable
    private fun details(navController: NavHostController) =
        InlineBannerAction(stringResource(Res.string.message_details)) { navController.openOnce(ConnectRoutes.REACH) }

    /** A second tap while the screen slides in opens nothing more. */
    private fun NavHostController.openOnce(route: String) = navigate(route) { launchSingleTop = true }
}
