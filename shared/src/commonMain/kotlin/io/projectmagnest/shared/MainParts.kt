package io.projectmagnest.shared

import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.home.ui.api.HomeRoutes
import io.projectmagnest.library.ui.api.LibraryRoutes
import io.projectmagnest.libui.ui.compose.uikit.BottomBarItem
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomBar
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.settings.ui.api.SettingsRoutes
import io.projectmagnest.shared.resources.Res
import io.projectmagnest.shared.resources.app_part_collections
import io.projectmagnest.shared.resources.app_part_home
import io.projectmagnest.shared.resources.app_part_library
import io.projectmagnest.shared.resources.app_part_settings

/**
 * The parts of the app that are one tap away (MOB-LIB-1). In the order of the bar.
 *
 * [Library] is where the app opens and where "back" leads, as long as [Home] is only a notice. With real content it takes over both
 * (MOB-LIB-17): `CONTENT_ROUTE` and `NavHostController.open` change together then.
 *
 * @param route its first screen.
 * @param inner screens further inside that keep the bar.
 */
internal enum class MainPart(
    val route: String,
    val icon: ImageVector,
    val label: StringResource,
    private val inner: Set<String> = emptySet(),
) {
    Home(HomeRoutes.MAIN, MagnestIcons.Home, Res.string.app_part_home),
    Library(LibraryRoutes.MAIN, MagnestIcons.Grid, Res.string.app_part_library),
    Collections(
        CollectionsRoutes.MAIN,
        MagnestIcons.Folder,
        Res.string.app_part_collections,
        inner = setOf(CollectionsRoutes.COLLECTION, CollectionsRoutes.SECTION, CollectionsRoutes.UNSORTED),
    ),
    Settings(SettingsRoutes.MAIN, MagnestIcons.Settings, Res.string.app_part_settings),
    ;

    companion object {
        /** `null` for a screen without the bar. */
        fun of(route: String?): MainPart? = entries.find { it.route == route || route in it.inner }
    }
}

internal val NavDestination.mainPart: MainPart? get() = MainPart.of(route)

@Composable
internal fun MainPartsBar(navController: NavHostController, modifier: Modifier = Modifier) {
    val entry by navController.currentBackStackEntryAsState()
    val currentEntry = entry ?: return
    val current = currentEntry.destination.mainPart ?: return
    val switch = remember { PartSwitch() }
    LaunchedEffect(currentEntry, switch.request) {
        switch.onArrived(current)
        if (switch.request == null) return@LaunchedEffect
        // A screen is resumed when its transition is over.
        currentEntry.lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        val next = switch.next(current) ?: return@LaunchedEffect
        if (next.part != current) navController.open(next.part)
        if (next.toFirst) navController.popBackStack(next.part.route, inclusive = false)
    }
    val shown = switch.shown(current)
    MagnestBottomBar(
        MainPart.entries.map { part ->
            BottomBarItem(stringResource(part.label), part.icon, isSelected = part == shown) { switch.onTap(part, current) }
        },
        modifier,
    )
}

/** Every part keeps its place while the user is in another one. Only the library lies below, so "back" leads there and then out. */
private fun NavHostController.open(part: MainPart) = navigate(part.route) {
    popUpTo(MainPart.Library.route) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
