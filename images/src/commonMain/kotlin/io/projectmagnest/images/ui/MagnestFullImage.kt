package io.projectmagnest.images.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import coil3.compose.AsyncImage

enum class FullImageState {
    /** Nothing to see yet. */
    Loading,

    /** The small preview, until the large one is there. */
    Small,

    /** The small preview, and the large one could not be loaded. */
    OnlySmall,
    Large,

    /** Neither could be loaded. */
    Failed,
}

/**
 * One image as large as the space allows, whole. The small preview, which the grid has already loaded, is there at once; the large one takes
 * its place.
 *
 * @param contentDescription read out once, whichever of the two is shown.
 * @param retryKey what could not be loaded is tried again when this changes.
 * @param overlay what to say about the state, above the image.
 */
@Composable
fun MagnestFullImage(
    smallUrl: String?,
    largeUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    retryKey: Any? = null,
    overlay: @Composable BoxScope.(FullImageState) -> Unit = {},
) {
    var small by remember(smallUrl) { mutableStateOf<Boolean?>(null) }
    var large by remember(largeUrl) { mutableStateOf<Boolean?>(null) }
    val state = fullImageState(small, large)
    Box(modifier) {
        if (large != true) {
            Layer(smallUrl, contentDescription.takeIf { small == true }, retryKey, hasFailed = small == false) { small = it }
        }
        Layer(largeUrl, contentDescription.takeIf { large == true }, retryKey, hasFailed = large == false) { large = it }
        overlay(state)
    }
}

/** @param small whether it could be loaded, `null` until that is known; the same for [large]. */
internal fun fullImageState(small: Boolean?, large: Boolean?): FullImageState = when {
    large == true -> FullImageState.Large
    small == true -> if (large == false) FullImageState.OnlySmall else FullImageState.Small
    small == false && large == false -> FullImageState.Failed
    else -> FullImageState.Loading
}

@Composable
private fun Layer(url: String?, contentDescription: String?, retryKey: Any?, hasFailed: Boolean, onResult: (Boolean?) -> Unit) {
    var attempt by remember(url) { mutableIntStateOf(0) }
    LaunchedEffect(url, retryKey) {
        if (url == null) {
            onResult(false)
        } else if (hasFailed) {
            onResult(null)
            attempt++
        }
    }
    if (url == null) return
    key(attempt) {
        AsyncImage(
            model = url,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            onSuccess = { onResult(true) },
            onError = { onResult(false) },
        )
    }
}
