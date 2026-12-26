package io.projectmagnest.saving.ui.queue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource
import io.projectmagnest.images.ui.MagnestRemoteImage
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.ui.compose.statusbar.AppStatusBarConfig
import io.projectmagnest.libui.ui.compose.statusbar.SetAppStatusBar
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.theme.MagnestTheme
import io.projectmagnest.saving.domain.queue.QueueInteractor
import io.projectmagnest.savingui.resources.Res
import io.projectmagnest.savingui.resources.saving_saved_image_description
import io.projectmagnest.savingui.resources.saving_saved_image_title

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class SavedImageViewModel(private val interactor: QueueInteractor) : BaseViewModel() {
    fun url(itemId: String): String? = interactor.previewUrl(itemId)
}

/** "Open" for an image that is in the library already, until the app has a page for images of the library. */
@Composable
internal fun SavedImageScreen(itemId: String, onBack: () -> Unit, viewModel: SavedImageViewModel = metroViewModel()) {
    val latestOnBack by rememberUpdatedState(onBack)
    val title = stringResource(Res.string.saving_saved_image_title)
    SetAppStatusBar(remember(title) { AppStatusBarConfig(title, onBack = { latestOnBack() }) })
    Box(Modifier.fillMaxSize().background(MagnestTheme.colors.background)) {
        MagnestRemoteImage(
            url = remember(itemId) { viewModel.url(itemId) },
            contentDescription = stringResource(Res.string.saving_saved_image_description),
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            placeholder = {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { MagnestLoader(MagnestTheme.colors.primary) }
            },
        )
    }
}
