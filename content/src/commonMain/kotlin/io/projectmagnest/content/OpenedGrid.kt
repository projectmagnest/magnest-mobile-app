package io.projectmagnest.content

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/** What a grid shows at the moment the user opens one of its images. @param name of the collection or section, if it is known. @param hasSections its collection has some. */
data class OpenedGrid(val grid: ImageGrid, val images: List<ServerImage>, val name: String? = null, val hasSections: Boolean = false)

/**
 * Hands the opened grid to the item view. Only in memory: a route carries ids, and after the end of the process the item view finds the
 * neighbours of its image on the server.
 */
@Inject
@SingleIn(AppScope::class)
class OpenedGridHolder {
    private var opened: OpenedGrid? = null

    fun open(opened: OpenedGrid) {
        this.opened = opened
    }

    /** Once, and only what belongs to this image. */
    fun take(grid: ImageGrid, imageId: String): OpenedGrid? {
        val taken = opened?.takeIf { it.grid == grid && it.images.any { image -> image.id == imageId } }
        opened = null
        return taken
    }
}
