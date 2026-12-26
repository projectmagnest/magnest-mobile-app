package io.projectmagnest.saving.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.saving.ui.api.SavingFeatureApi
import io.projectmagnest.saving.ui.api.SavingRoutes
import io.projectmagnest.saving.ui.queue.QueueScreen

/**
 * The upload queue inside the app. Sharing has a window of its own, see [ShareFlow].
 *
 * @param imageRoute the item view of an image that is in the library already.
 */
class SavingFeatureImpl(private val imageRoute: (id: String) -> String) : SavingFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(SavingRoutes.QUEUE) {
            QueueScreen(
                onBack = { navController.popBackStack(SavingRoutes.QUEUE, inclusive = true) },
                onOpenImage = { navController.navigate(imageRoute(it)) { launchSingleTop = true } },
            )
        }
    }
}
