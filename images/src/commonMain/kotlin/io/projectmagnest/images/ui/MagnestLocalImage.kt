package io.projectmagnest.images.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import okio.Path.Companion.toPath
import io.projectmagnest.libui.ui.theme.MagnestTheme

/**
 * An image file on the phone, read no larger than it is shown. While it loads, and when this phone cannot show the format, a neutral
 * surface is there instead.
 */
@Composable
fun MagnestLocalImage(
    path: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    AsyncImage(
        model = path.toPath(),
        contentDescription = contentDescription,
        modifier = modifier.background(MagnestTheme.colors.surfaceVariant),
        contentScale = contentScale,
    )
}
