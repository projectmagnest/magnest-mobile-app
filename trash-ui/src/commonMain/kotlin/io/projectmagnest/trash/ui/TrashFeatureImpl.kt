package io.projectmagnest.trash.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.projectmagnest.libui.nav.OnLeaving
import io.projectmagnest.trash.ui.api.TrashFeatureApi
import io.projectmagnest.trash.ui.api.TrashRoutes
import io.projectmagnest.trash.ui.image.TrashedImageScreen
import io.projectmagnest.trash.ui.screen.TrashScreen

/** Attaches the trash destinations to the app's `NavHost`. */
class TrashFeatureImpl : TrashFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = TrashRoutes.MAIN) { entry ->
            TrashScreen(
                onBack = { navController.popBackStack(TrashRoutes.MAIN, inclusive = true) },
                onOpenImage = { navController.navigate(TrashRoutes.image(it)) { launchSingleTop = true } },
                onLeaving = { navController.OnLeaving(entry, it) },
            )
        }
        navGraphBuilder.composable(
            route = TrashRoutes.IMAGE,
            arguments = listOf(navArgument(TrashRoutes.ARG_ID) { type = NavType.StringType }),
        ) {
            TrashedImageScreen(onBack = { navController.popBackStack(TrashRoutes.IMAGE, inclusive = true) })
        }
    }
}
