package io.projectmagnest.images.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import okio.Path.Companion.toPath
import io.projectmagnest.libui.ui.theme.MagnestTheme
import kotlin.math.roundToInt

/** Only [area] of an image file, filling the space like [MagnestLocalImage] does; nothing beside the area is ever seen. */
@Composable
fun MagnestLocalImagePart(path: String, area: ImageArea, contentDescription: String?, modifier: Modifier = Modifier) {
    val described = if (contentDescription == null) Modifier else Modifier.semantics { this.contentDescription = contentDescription }
    BoxWithConstraints(modifier.background(MagnestTheme.colors.surfaceVariant).clipToBounds().then(described)) {
        val scale = maxOf(constraints.maxWidth.toFloat() / area.width, constraints.maxHeight.toFloat() / area.height)
        val whole = Size(area.imageWidth * scale, area.imageHeight * scale)
        val context = LocalPlatformContext.current
        // The file can be replaced by its cropped part under the same name: then the picture in the memory must not be used again.
        val request = remember(path, whole, context) {
            ImageRequest.Builder(context)
                .data(path.toPath())
                .size(whole.width.roundToInt().coerceIn(1, MOST_SIDE), whole.height.roundToInt().coerceIn(1, MOST_SIDE))
                .memoryCacheKeyExtra("whole", "true")
                .build()
        }
        val painter = rememberAsyncImagePainter(request)
        Canvas(Modifier.fillMaxSize()) {
            val left = size.width / 2 - (area.left + area.width / 2f) * scale
            val top = size.height / 2 - (area.top + area.height / 2f) * scale
            translate(left, top) { with(painter) { draw(whole) } }
        }
    }
}

private const val MOST_SIDE = 2048
