package io.projectmagnest.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.saving.ui.SaveInto
import io.projectmagnest.saving.ui.ShareFlow

/** The UI of the window for shared images: like [AppRoot], but nothing is drawn behind the sheet, so the other app stays visible. */
@Composable
internal fun ShareRoot(
    graph: SharedGraph,
    images: List<String>,
    into: SaveInto?,
    onSaved: () -> Unit,
    onClose: () -> Unit,
    onConnect: () -> Unit,
    onSeeUploads: () -> Unit,
) {
    CompositionLocalProvider(LocalMetroViewModelFactory provides graph.metroViewModelFactory) {
        MagnestTheme { ShareFlow(images, into, onSaved, onClose, onConnect, onSeeUploads) }
    }
}
