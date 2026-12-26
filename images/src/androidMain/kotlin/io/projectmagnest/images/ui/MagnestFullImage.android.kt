package io.projectmagnest.images.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import coil3.gif.AnimatedImageDecoder
import coil3.request.ImageRequest
import io.projectmagnest.libcommon.logging.Reporter
import me.saket.telephoto.subsamplingimage.SubSamplingImage
import me.saket.telephoto.subsamplingimage.SubSamplingImageErrorReporter
import me.saket.telephoto.subsamplingimage.SubSamplingImageSource
import me.saket.telephoto.subsamplingimage.rememberSubSamplingImageState
import me.saket.telephoto.subsamplingimage.util.canBeSubSampled
import me.saket.telephoto.zoomable.ZoomableContentLocation
import me.saket.telephoto.zoomable.ZoomableState
import okio.Path.Companion.toPath
import java.io.IOException

@Composable
internal actual fun ImageInParts(path: String, size: Size, zoom: ZoomableState, onUnsupported: () -> Unit) {
    val context = LocalContext.current
    val latestOnUnsupported by rememberUpdatedState(onUnsupported)
    val source = remember(path) { SubSamplingImageSource.file(path.toPath()) }
    val canBeRead by produceState<Boolean?>(null, source) { value = source.canBeSubSampled(context) }
    if (canBeRead == false) LaunchedEffect(source) { latestOnUnsupported() }
    if (canBeRead != true) return
    val state = rememberSubSamplingImageState(
        imageSource = source,
        zoomableState = zoom,
        errorReporter = remember {
            object : SubSamplingImageErrorReporter {
                override fun onImageLoadingFailed(e: IOException, imageSource: SubSamplingImageSource) {
                    Reporter.warn("an image could not be read in parts", where = "ImageInParts", exception = e)
                    latestOnUnsupported()
                }
            }
        },
    )
    // The state above knows the size only once the file is open, and until then the image would be nowhere.
    SideEffect { zoom.setContentLocation(ZoomableContentLocation.unscaledAndTopLeftAligned(size)) }
    SubSamplingImage(state, contentDescription = null, Modifier.fillMaxSize())
}

internal actual fun ImageRequest.Builder.animated(): ImageRequest.Builder = decoderFactory(AnimatedImageDecoder.Factory())
