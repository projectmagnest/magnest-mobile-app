package io.projectmagnest.shared

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import io.projectmagnest.libui.ui.theme.MagnestTheme

/** The whole UI of both apps: the ViewModel factory, the theme and the host [AppNavHost]. */
@Composable
internal fun AppRoot(graph: SharedGraph, startRoute: String) {
    CompositionLocalProvider(LocalMetroViewModelFactory provides graph.metroViewModelFactory) {
        MagnestTheme {
            AppNavHost(
                graph.hostExtensions,
                graph.hostBanner,
                graph.editMessages,
                graph.entryRequests,
                startRoute,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
