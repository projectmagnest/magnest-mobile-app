package io.projectmagnest.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.library.ui.api.LibraryRoutes
import io.projectmagnest.libui.ui.compose.uikit.BottomBarItem
import io.projectmagnest.libui.ui.compose.uikit.MagnestBottomBar
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.settings.ui.api.SettingsRoutes
import io.projectmagnest.shared.resources.Res
import io.projectmagnest.shared.resources.app_part_collections
import io.projectmagnest.shared.resources.app_part_library
import io.projectmagnest.shared.resources.app_part_settings

/** The parts of the app that are one tap away (MOB-LIB-1). The first one is where the app opens and where "back" leads. */
internal enum class MainPart(val route: String, val icon: ImageVector, val label: StringResource) {
    Library(LibraryRoutes.MAIN, MagnestIcons.Grid, Res.string.app_part_library),
    Collections(CollectionsRoutes.MAIN, MagnestIcons.Folder, Res.string.app_part_collections),
    Settings(SettingsRoutes.MAIN, MagnestIcons.Settings, Res.string.app_part_settings),
}

internal fun NavDestination.isMainPart(): Boolean = MainPart.entries.any { it.route == route }

/** Shown on the first screen of a part only. */
@Composable
internal fun MainPartsBar(navController: NavHostController) {
    val entry by navController.currentBackStackEntryAsState()
    val current = entry?.destination?.takeIf { it.isMainPart() } ?: return
    MagnestBottomBar(
        MainPart.entries.map { part ->
            BottomBarItem(stringResource(part.label), part.icon, isSelected = part.route == current.route) { navController.open(part) }
        },
    )
}

/** Every part keeps its place while the user is in another one. Only the library lies below, so "back" leads there and then out. */
private fun NavHostController.open(part: MainPart) = navigate(part.route) {
    popUpTo(MainPart.Library.route) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
