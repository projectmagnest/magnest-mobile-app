package io.projectmagnest.shared

import io.projectmagnest.libui.ui.compose.uikit.LocalBottomOverlap
import io.projectmagnest.libui.ui.compose.uikit.overlapAbove
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.asPaddingValues
import io.projectmagnest.item.ui.api.ItemRoutes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.editing.EditMessages
import io.projectmagnest.featureapi.FeaturesHolder
import io.projectmagnest.connect.ui.api.ConnectRoutes
import io.projectmagnest.library.ui.api.LibraryRoutes
import io.projectmagnest.libui.host.HostExtension
import io.projectmagnest.libui.nav.AppTransitions
import io.projectmagnest.libui.ui.compose.statusbar.AppMenuController
import io.projectmagnest.libui.ui.compose.statusbar.AppMenuSheetContent
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBar
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarController
import io.projectmagnest.libui.ui.compose.statusbar.LocalAppMenuController
import io.projectmagnest.libui.ui.compose.statusbar.LocalAppStatusBarController
import io.projectmagnest.libui.ui.compose.uikit.AppSnackbarController
import io.projectmagnest.libui.ui.compose.uikit.LocalAppSnackbarController
import io.projectmagnest.libui.ui.compose.uikit.TopSnackbarHost
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomSheet
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.shared.message.HostBanner
import io.projectmagnest.shared.resources.Res
import io.projectmagnest.shared.resources.app_back
import io.projectmagnest.shared.resources.app_menu

/** Where the app opens: the launch screen, which waits for `StartupReadiness` and then leads on as the new root. */
internal const val START_ROUTE = ConnectRoutes.LAUNCH

/** The first screen of the app itself, for a user who is connected. */
internal const val CONTENT_ROUTE = LibraryRoutes.MAIN

/** Screens that have the whole window from their first frame and draw their own bars (PRJ-UI-05). */
private val FullWindowRoutes = setOf(ItemRoutes.VIEW)

/**
 * The app's single `NavHost` and the host chrome around it.
 *
 * - **Destinations come from the registry**: every feature registered in [registerFeatures] attaches its own
 *   graph; the host knows no screens. The start destination is [START_ROUTE]
 *   unless an entry point asks for another one.
 * - **Chrome lives outside the `NavHost`** and is driven by screens through CompositionLocal controllers:
 *   the app bar (`SetAppStatusBar`), the screen banner (`SetAppSnackbar`) and the app menu
 *   (`SetAppMenuOptions`). Banners are layered by nesting `TopSnackbarHost`s — outermost = highest
 *   priority — so a host-level notice (session, connectivity) is added as an outer host around this one.
 * - **The bar with the main parts** ([MainPartsBar]) is the host's own: it leads from one feature to another. It lies
 *   over the last bit of the content, which shows behind its rounded corners; screens learn how much from [LocalBottomOverlap].
 * - **Messages about the server and the session** ([HostBanner]) lie between the app bar and the content of the main parts.
 * - **How a change went, with "Undo"** ([EditMessages]), lies above the content and leaves the bar with the main parts free.
 * - **Optional modules extend the host without the host knowing them**: [hostExtensions] (a set
 *   from the graph, empty on a Core-only install) are nested around the screen banner host, lowest `order`
 *   outermost. See [HostExtension].
 * - **One motion for every screen**: [AppTransitions] is set on the `NavHost`, so destinations do not name it and the
 *   back swipe follows the finger everywhere.
 * - **Insets are handled once, here**: both apps draw edge-to-edge; the `NavHost` is padded from the
 *   navigation bar (the home indicator on iOS) and consumes the status-bar inset while the app bar (which pads
 *   itself) is shown. A destination that called `SetFullBleed` gets the whole window,
 *   and so does one of [FullWindowRoutes].
 *
 * @param startRoute read once, when the host enters the composition; a registered route **without** arguments.
 */
@Composable
internal fun AppNavHost(
    hostExtensions: Set<HostExtension>,
    banner: HostBanner,
    editMessages: EditMessages,
    entryRequests: EntryRequests,
    startRoute: String,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val statusBarController = remember { AppStatusBarController() }
    val snackbarController = remember { AppSnackbarController() }
    val menuController = remember { AppMenuController() }

    // Menu options are screen-owned, but the menu outlives destinations: forget the previous screen's options
    // on every destination change. The arriving screen re-declares its own when it resumes.
    DisposableEffect(navController) {
        val listener = NavController.OnDestinationChangedListener { _, _, _ -> menuController.reset() }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }

    FollowEntryRequests(entryRequests, navController)

    CompositionLocalProvider(
        LocalAppStatusBarController provides statusBarController,
        LocalAppSnackbarController provides snackbarController,
        LocalAppMenuController provides menuController,
    ) {
        val extensions = remember(hostExtensions) { hostExtensions.sortedBy { it.order } }
        WrapWithExtensions(extensions, navController) {
            // Screen-raised banner — anchored to the top of the whole app, so it overlaps the app bar.
            val snackbarRequest = snackbarController.request
            TopSnackbarHost(
                data = snackbarRequest?.data,
                onRetry = snackbarRequest?.onRetry,
                onClose = snackbarRequest?.onClose,
                onDismiss = snackbarRequest?.onDismiss ?: {},
                modifier = modifier.background(MagnestTheme.colors.surface),
            ) {
                val entry by navController.currentBackStackEntryAsState()
                val fillsWindow = entry?.destination?.route in FullWindowRoutes
                // The bar of the screen below is only hidden: it is there again at once when the user comes back.
                val barConfig = statusBarController.config.takeUnless { fillsWindow }
                // The launch screen fills the window until the next screen has taken over: bars that came earlier would squeeze it.
                val isMainPart = entry?.destination?.mainPart != null && !statusBarController.isFullBleed
                Column(modifier = Modifier.fillMaxSize()) {
                    if (barConfig != null) {
                        AppStatusBar(
                            config = barConfig,
                            onMenuClick = if (menuController.hasItems) menuController::open else null,
                            menuContentDescription = stringResource(Res.string.app_menu),
                            backContentDescription = stringResource(Res.string.app_back),
                        )
                    }
                    if (isMainPart) banner.Show(navController)
                    val contentModifier = Modifier
                        .weight(1f)
                        // Above the bar with the main parts nothing is left to pad: the bar keeps clear of the system's.
                        .let { if (statusBarController.isFullBleed || isMainPart || fillsWindow) it else it.navigationBarsPadding() }
                        .let { if (isMainPart) it.consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)) else it }
                        .let { if (barConfig != null) it.consumeWindowInsets(WindowInsets.statusBars) else it }
                    val systemBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val overlap = if (isMainPart) MagnestTheme.dimens.radiusPanel else 0.dp
                    val isBehindSystemBar = statusBarController.isFullBleed || fillsWindow
                    editMessages.Host(
                        onOpenImage = { navController.navigate(ItemRoutes.single(it)) { launchSingleTop = true } },
                        modifier = contentModifier,
                        bottomPadding = if (isBehindSystemBar) systemBar else overlap,
                        isHeld = statusBarController.isFullBleed,
                    ) {
                        CompositionLocalProvider(LocalBottomOverlap provides overlap) {
                            NavHost(
                                navController = navController,
                                startDestination = startRoute,
                                modifier = Modifier.fillMaxSize(),
                                enterTransition = {
                                    when {
                                        isLaunch() -> EnterTransition.None
                                        isBetweenParts() -> AppTransitions.partEnter
                                        else -> AppTransitions.enter(this)
                                    }
                                },
                                exitTransition = {
                                    when {
                                        isLaunch() -> ExitTransition.None
                                        isBetweenParts() -> AppTransitions.partExit
                                        else -> AppTransitions.exit(this)
                                    }
                                },
                                popEnterTransition = { if (isBetweenParts()) AppTransitions.partEnter else AppTransitions.popEnter(this) },
                                popExitTransition = { if (isBetweenParts()) AppTransitions.partExit else AppTransitions.popExit(this) },
                                predictivePopEnterTransition = AppTransitions.predictivePopEnter,
                                predictivePopExitTransition = AppTransitions.predictivePopExit,
                            ) {
                                FeaturesHolder.features().forEach { feature ->
                                    feature.registerGraph(navGraphBuilder = this, navController = navController)
                                }
                            }
                        }
                    }
                    if (isMainPart) MainPartsBar(navController, Modifier.overlapAbove(overlap))
                }

                if (menuController.isOpen) {
                    MagnestBottomSheet(onDismissRequest = menuController::close) {
                        AppMenuSheetContent(items = menuController.items, onClose = menuController::close)
                    }
                }
            }
        }
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isBetweenParts(): Boolean =
    initialState.destination.mainPart.let { from -> from != null && targetState.destination.mainPart.let { it != null && it != from } }

/** Without a transition: during one, the next screen would be there without its app bar, and then jump. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isLaunch(): Boolean = initialState.destination.route == START_ROUTE

/** Nests [extensions] (sorted, outermost first) around [content]. */
@Composable
private fun WrapWithExtensions(
    extensions: List<HostExtension>,
    navController: NavHostController,
    content: @Composable () -> Unit,
) {
    if (extensions.isEmpty()) {
        content()
        return
    }
    extensions.first().Wrap(navController) {
        WrapWithExtensions(extensions.drop(1), navController, content)
    }
}
