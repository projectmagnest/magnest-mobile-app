package io.projectmagnest.saving.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.projectmagnest.saving.ui.api.SavingRoutes
import io.projectmagnest.saving.ui.sheet.SaveSheet

/**
 * Everything the window for shared images shows. It lies over another app, so it has its own `NavHost` without a background, bars or
 * banners. The destination also gives the ViewModel a saved state that nobody outside can fill: that of the activity would start with
 * what the other app sent.
 *
 * @param images addresses of the shared images, as the other app sent them.
 * @param into the place the images were added from; `null`: the one of the last save is chosen.
 * @param onSaved only the short message at the bottom is left: the window may become as small as that.
 * @param onClose the window has nothing left to do.
 * @param onConnect to the app, to connect to a server.
 * @param onSeeUploads to the app, to its upload queue.
 */
@Composable
fun ShareFlow(
    images: List<String>,
    into: SaveInto?,
    onSaved: () -> Unit,
    onClose: () -> Unit,
    onConnect: () -> Unit,
    onSeeUploads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = rememberNavController(),
        startDestination = SavingRoutes.SHEET,
        modifier = modifier,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
    ) {
        composable(SavingRoutes.SHEET) { SaveSheet(images, into, onSaved, onClose, onConnect, onSeeUploads) }
    }
}
