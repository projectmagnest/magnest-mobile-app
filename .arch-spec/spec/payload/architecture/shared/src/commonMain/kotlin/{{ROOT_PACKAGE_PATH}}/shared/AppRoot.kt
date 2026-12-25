package {{ROOT_PACKAGE}}.shared

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import {{ROOT_PACKAGE}}.libui.ui.theme.{{THEME_PREFIX}}Theme

/** The whole UI of both apps: the ViewModel factory, the theme and the host [AppNavHost]. */
@Composable
internal fun AppRoot(graph: SharedGraph, startRoute: String) {
    CompositionLocalProvider(LocalMetroViewModelFactory provides graph.metroViewModelFactory) {
        {{THEME_PREFIX}}Theme {
            AppNavHost(graph.hostExtensions, startRoute, modifier = Modifier.fillMaxSize())
        }
    }
}
