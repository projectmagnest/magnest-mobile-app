package io.projectmagnest.saving.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import io.projectmagnest.saving.ui.api.SavingFeatureApi

/** The feature inside the app. It has no screen there yet: sharing has a window of its own, see [ShareFlow]. */
class SavingFeatureImpl : SavingFeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) = Unit
}
