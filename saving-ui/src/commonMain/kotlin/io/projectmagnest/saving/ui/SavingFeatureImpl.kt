package io.projectmagnest.saving.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.savedstate.read
import io.projectmagnest.saving.ui.api.SavingFeatureApi
import io.projectmagnest.saving.ui.api.SavingRoutes
import io.projectmagnest.saving.ui.queue.QueueScreen
import io.projectmagnest.saving.ui.queue.SavedImageScreen

/** The upload queue inside the app. Sharing has a window of its own, see [ShareFlow]. */
class SavingFeatureImpl : SavingFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(SavingRoutes.QUEUE) {
            QueueScreen(
                onBack = { navController.popBackStack(SavingRoutes.QUEUE, inclusive = true) },
                onOpenImage = { navController.navigate(SavingRoutes.savedImage(it)) },
            )
        }
        navGraphBuilder.composable(
            SavingRoutes.SAVED_IMAGE,
            arguments = listOf(navArgument(SavingRoutes.ARG_ITEM) { type = NavType.StringType }),
        ) { entry ->
            val itemId = entry.arguments?.read { getString(SavingRoutes.ARG_ITEM) }.orEmpty()
            SavedImageScreen(itemId, onBack = { navController.popBackStack(SavingRoutes.SAVED_IMAGE, inclusive = true) })
        }
    }
}
