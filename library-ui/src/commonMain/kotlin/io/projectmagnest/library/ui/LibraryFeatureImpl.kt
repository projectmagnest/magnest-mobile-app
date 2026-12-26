package io.projectmagnest.library.ui

import io.projectmagnest.libui.nav.OnLeaving
import io.projectmagnest.images.ui.rememberReturn
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.library.ui.api.LibraryFeatureApi
import io.projectmagnest.library.ui.api.LibraryRoutes
import io.projectmagnest.library.ui.screen.LibraryScreen

/**
 * Attaches the library to the app's `NavHost`.
 *
 * @param uploadsRoute the upload queue.
 * @param rememberAddImages lets the user pick images of the phone and opens the sheet for them; `null` where that does not exist yet.
 * @param imageRoute the item view of one image, by its id.
 * @param trashRoute what the user deleted.
 */
class LibraryFeatureImpl(
    private val uploadsRoute: String,
    private val rememberAddImages: @Composable () -> (() -> Unit)?,
    private val imageRoute: (id: String) -> String,
    private val trashRoute: String,
) : LibraryFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = LibraryRoutes.MAIN) { entry ->
            LibraryScreen(
                onUploads = { navController.navigate(uploadsRoute) { launchSingleTop = true } },
                onAddImages = rememberAddImages(),
                onOpenImage = { navController.navigate(imageRoute(it)) { launchSingleTop = true } },
                onTrash = { navController.navigate(trashRoute) { launchSingleTop = true } },
                gridReturn = entry.rememberReturn(),
                onLeaving = { navController.OnLeaving(entry, it) },
            )
        }
    }
}
