package io.projectmagnest.content

import io.projectmagnest.files.FileUrlResolver
import kotlin.time.Instant

/**
 * One image of the user on the server, as the grids need it.
 *
 * @param width in pixels, as the image is shown.
 * @param title the user's own, if there is one.
 * @param animatedFormat the name of the format of a moving image, such as `GIF`; `null` for every other image.
 */
data class ServerImage(
    val id: String,
    val width: Int,
    val height: Int,
    val savedAt: Instant,
    val title: String? = null,
    val animatedFormat: String? = null,
)

/** 400 pixels wide, a still image also for a moving one. Not to be stored (IMG-03). */
fun FileUrlResolver.smallPreviewUrl(imageId: String): String? = fileUrl("$imageId/preview/small")

/** 1200 pixels wide, or the image's own width if that is less; still like the small one. Not to be stored (IMG-03). */
fun FileUrlResolver.mediumPreviewUrl(imageId: String): String? = fileUrl("$imageId/preview/medium")
