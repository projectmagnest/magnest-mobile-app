package io.projectmagnest.collections.ui

import io.projectmagnest.libui.nav.OnLeaving
import androidx.savedstate.read
import io.projectmagnest.images.ui.rememberReturn
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.projectmagnest.collections.ui.api.CollectionsFeatureApi
import io.projectmagnest.collections.ui.api.CollectionsRoutes
import io.projectmagnest.collections.ui.collection.CollectionScreen
import io.projectmagnest.collections.ui.screen.CollectionsScreen

/**
 * Attaches the collections to the app's `NavHost`.
 *
 * @param rememberAddImages lets the user pick images of the phone and opens the sheet for them with a collection chosen, given by its id
 *   (`null` for Unsorted) and name; `null` where that does not exist yet.
 * @param imageRoute the item view of one image, by its id and that of the collection it is opened from, `null` for Unsorted.
 */
class CollectionsFeatureImpl(
    private val rememberAddImages: @Composable (id: String?, name: String?) -> (() -> Unit)?,
    private val imageRoute: (id: String, collectionId: String?) -> String,
) : CollectionsFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        val onBack: () -> Unit = { navController.popBackStack(CollectionsRoutes.MAIN, inclusive = false) }
        navGraphBuilder.composable(route = CollectionsRoutes.MAIN) {
            CollectionsScreen(
                onOpen = { id ->
                    navController.navigate(if (id == null) CollectionsRoutes.UNSORTED else CollectionsRoutes.collection(id)) {
                        launchSingleTop = true
                    }
                },
            )
        }
        val onOpenImage: (String, String?) -> Unit = { id, collectionId ->
            navController.navigate(imageRoute(id, collectionId)) { launchSingleTop = true }
        }
        navGraphBuilder.composable(route = CollectionsRoutes.UNSORTED) { entry ->
            CollectionScreen(onBack, rememberAddImages, {
                onOpenImage(it, null)
            }, entry.rememberReturn(), { navController.OnLeaving(entry, it) })
        }
        navGraphBuilder.composable(
            route = CollectionsRoutes.COLLECTION,
            arguments = listOf(navArgument(CollectionsRoutes.ARG_ID) { type = NavType.StringType }),
        ) { entry ->
            val collectionId = entry.arguments?.read { getString(CollectionsRoutes.ARG_ID) }
            CollectionScreen(onBack, rememberAddImages, {
                onOpenImage(it, collectionId)
            }, entry.rememberReturn(), { navController.OnLeaving(entry, it) })
        }
    }
}
