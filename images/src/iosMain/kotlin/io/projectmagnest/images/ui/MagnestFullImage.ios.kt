package io.projectmagnest.images.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Size
import coil3.request.ImageRequest
import me.saket.telephoto.zoomable.ZoomableState

/** Not on iOS yet: the image is shown in one piece, reduced. */
@Composable
internal actual fun ImageInParts(path: String, size: Size, zoom: ZoomableState, onUnsupported: () -> Unit) =
    LaunchedEffect(path) { onUnsupported() }

/** Not on iOS yet: its first frame is shown. */
internal actual fun ImageRequest.Builder.animated(): ImageRequest.Builder = this
