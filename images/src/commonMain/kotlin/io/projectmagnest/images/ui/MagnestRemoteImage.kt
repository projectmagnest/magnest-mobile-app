package io.projectmagnest.images.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.SubcomposeAsyncImage
import io.projectmagnest.libui.ui.theme.MagnestTheme

/**
 * A server image, fetched through the app's one loader (Coil's singleton, see `ImageLoaderStartup`).
 *
 * [placeholder] is drawn while loading, on failure, and when [url] is `null` — the three cases look the same on
 * purpose: an image that cannot load is not an error the user can act on. Defaults to a neutral surface.
 *
 * @param retryKey an image that could not be loaded is tried again when this changes, for example when the server is reached again.
 */
@Composable
fun MagnestRemoteImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    retryKey: Any? = null,
    placeholder: @Composable () -> Unit = { DefaultPlaceholder() },
) {
    if (url == null) {
        Box(modifier) { placeholder() }
        return
    }
    // Only an image that failed is started again; one that is there is not touched.
    var attempt by remember(url) { mutableIntStateOf(0) }
    var hasFailed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(retryKey) {
        if (hasFailed) {
            hasFailed = false
            attempt++
        }
    }
    key(attempt) {
        SubcomposeAsyncImage(
            model = url,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
            loading = { placeholder() },
            error = { placeholder() },
            onError = { hasFailed = true },
        )
    }
}

@Composable
private fun DefaultPlaceholder() {
    Box(Modifier.fillMaxSize().background(MagnestTheme.colors.surfaceVariant))
}
