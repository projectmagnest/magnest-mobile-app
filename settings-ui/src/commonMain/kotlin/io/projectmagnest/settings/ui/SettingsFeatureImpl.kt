package io.projectmagnest.settings.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import io.projectmagnest.settings.ui.api.SettingsFeatureApi
import io.projectmagnest.settings.ui.api.SettingsRoutes
import io.projectmagnest.settings.ui.screen.SettingsScreen

/** Attaches the settings to the app's `NavHost`. They are one of the app's main parts. */
class SettingsFeatureImpl : SettingsFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = SettingsRoutes.MAIN) { SettingsScreen() }
    }
}
