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
 * @param imageRoute the item view of an image that is on the server already; one that is hidden from the library, in its hidden collection.
 */
class SavingFeatureImpl(private val imageRoute: (id: String, collectionId: String?) -> String) : SavingFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(SavingRoutes.QUEUE) {
            QueueScreen(
                onBack = { navController.popBackStack(SavingRoutes.QUEUE, inclusive = true) },
                onOpenImage = { id, collectionId -> navController.navigate(imageRoute(id, collectionId)) { launchSingleTop = true } },
            )
        }
    }
}
