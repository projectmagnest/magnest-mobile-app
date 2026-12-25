package io.projectmagnest.shared.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.combine
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.auth.session.EndedSessionBehavior
import io.projectmagnest.auth.session.SessionNotice
import io.projectmagnest.auth.session.SessionPolicy
import io.projectmagnest.auth.session.SessionRoute
import io.projectmagnest.auth.session.SessionShell
import io.projectmagnest.libui.host.HostExtension
import io.projectmagnest.libui.nav.navigateAsRoot
import io.projectmagnest.libui.ui.compose.statusbar.LocalAppMenuController
import io.projectmagnest.libui.ui.compose.uikit.LocalAppSnackbarController
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarData
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarHost
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarStyle
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.shared.resources.Res
import io.projectmagnest.shared.resources.session_notice_access_changed
import io.projectmagnest.shared.resources.session_notice_ended
import io.projectmagnest.shared.resources.session_notice_expired
import io.projectmagnest.shared.resources.session_notice_inactivity
import io.projectmagnest.shared.resources.session_notice_sign_in_again
import io.projectmagnest.shared.resources.session_notice_signed_in_elsewhere

/**
 * The session's part of the host, contributed to `AppNavHost` through the `HostExtension` set. Two jobs:
 *
 * 1. **Navigation follows the session** ([SessionPolicy.route]). Re-evaluated on every session change *and* every back-stack
 *    change, so it is idempotent and survives a recreated activity and a restored process. Re-rooting also closes the app menu
 *    and clears a banner the previous screen left (UI-25).
 * 2. **The session notice** in the outermost banner host, because it explains why the user is suddenly on the sign-in screen. With
 *    [EndedSessionBehavior.KeepContent] the user stays, and the notice's action opens sign-in on top of the content.
 */
@Inject
@ContributesIntoSet(AppScope::class)
internal class SessionHostExtension(
    private val shell: SessionShell,
    private val config: SessionHostConfig,
) : HostExtension {

    override val order: Int = ORDER

    @Composable
    override fun Wrap(navController: NavHostController, content: @Composable () -> Unit) {
        val notice by shell.notice.collectAsStateWithLifecycle()
        val menu = LocalAppMenuController.current
        val screenBanner = LocalAppSnackbarController.current

        LaunchedEffect(navController) {
            // currentBackStackEntryFlow emits only once the NavHost has set its graph, so navigating is safe here.
            combine(shell.authState, navController.currentBackStackEntryFlow) { state, entry ->
                val screen = entry.destination.route
                if (screen in config.launchRoutes) return@combine SessionRoute.None
                SessionPolicy.route(SessionPolicy.destination(state, config.onEnded), onSignInScreen = screen == config.signInRoute)
            }.collect { route ->
                when (route) {
                    SessionRoute.ToSignIn -> {
                        menu.close()
                        screenBanner.clear()
                        navController.navigateAsRoot(config.signInRoute)
                    }
                    SessionRoute.LeaveSignIn -> navController.leaveSignIn()
                    SessionRoute.None -> Unit
                }
            }
        }

        val keepsContent = config.onEnded == EndedSessionBehavior.KeepContent
        TopSnackbarHost(
            data = notice?.toSnackbarData(canSignIn = keepsContent),
            onRetry = {
                shell.dismissNotice()
                navController.navigate(config.signInRoute) { launchSingleTop = true }
            },
            onClose = shell::dismissNotice,
            onDismiss = shell::dismissNotice,
            content = content,
        )
    }

    /** Back to the content the user signed in from; to the start of the app when sign-in was the root. */
    private fun NavHostController.leaveSignIn() {
        if (previousBackStackEntry != null) {
            popBackStack()
        } else {
            graph.startDestinationRoute?.let(::navigateAsRoot)
        }
    }

    private companion object {
        /** Outermost of the host layers: the session explains why everything else just disappeared. */
        const val ORDER = 10
    }
}

@Composable
private fun SessionNotice.toSnackbarData(canSignIn: Boolean): TopSnackbarData = TopSnackbarData(
    title = stringResource(
        when (this) {
            SessionNotice.Expired -> Res.string.session_notice_expired
            SessionNotice.Inactivity -> Res.string.session_notice_inactivity
            SessionNotice.SignedInElsewhere -> Res.string.session_notice_signed_in_elsewhere
            SessionNotice.AccessChanged -> Res.string.session_notice_access_changed
            SessionNotice.Ended -> Res.string.session_notice_ended
        },
    ),
    description = stringResource(Res.string.session_notice_sign_in_again),
    style = TopSnackbarStyle.Info,
    icon = MagnestIcons.Info,
    showRetry = canSignIn,
    showClose = true,
)
