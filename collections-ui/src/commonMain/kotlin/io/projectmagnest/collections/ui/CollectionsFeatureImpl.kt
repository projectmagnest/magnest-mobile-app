package io.projectmagnest.collections.ui

import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.libui.nav.OnLeaving
import androidx.navigation.NavBackStackEntry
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
 * @param imageRoute the item view of one image, by its id and the grid it is opened from.
 */
class CollectionsFeatureImpl(
    private val rememberAddImages: @Composable (id: String?, name: String?, section: NamedSection?) -> (() -> Unit)?,
    private val imageRoute: (id: String, grid: ImageGrid) -> String,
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
        val onOpenImage: (String, ImageGrid) -> Unit = { id, grid ->
            navController.navigate(imageRoute(id, grid)) { launchSingleTop = true }
        }
        val page: @Composable (NavBackStackEntry, () -> Unit) -> Unit = { entry, onBackFrom ->
            val collectionId = entry.arguments?.read { getStringOrNull(CollectionsRoutes.ARG_ID) }
            CollectionScreen(
                onBack = onBackFrom,
                rememberAddImages = rememberAddImages,
                onOpenImage = onOpenImage,
                onOpenSection = { id ->
                    if (collectionId != null) navController.navigate(CollectionsRoutes.section(collectionId, id)) { launchSingleTop = true }
                },
                gridReturn = entry.rememberReturn(),
                onLeaving = { navController.OnLeaving(entry, it) },
            )
        }
        val id = navArgument(CollectionsRoutes.ARG_ID) { type = NavType.StringType }
        val section = navArgument(CollectionsRoutes.ARG_SECTION) { type = NavType.StringType }
        navGraphBuilder.composable(route = CollectionsRoutes.UNSORTED) { page(it, onBack) }
        navGraphBuilder.composable(route = CollectionsRoutes.COLLECTION, arguments = listOf(id)) { page(it, onBack) }
        // A section is opened from its collection only.
        navGraphBuilder.composable(route = CollectionsRoutes.SECTION, arguments = listOf(id, section)) { entry ->
            page(entry) { navController.popBackStack(CollectionsRoutes.SECTION, inclusive = true) }
        }
    }
}
