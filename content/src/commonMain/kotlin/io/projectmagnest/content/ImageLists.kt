package io.projectmagnest.content

/** A grid of images, in the order the server gives it: the newest first, in a collection by the date an image was added. */
sealed interface ImageGrid {
    data object Library : ImageGrid

    /** Every image that is in no collection. */
    data object Unsorted : ImageGrid

    data class Collection(val id: String) : ImageGrid
}

interface ImageLists {
    suspend fun page(grid: ImageGrid, cursor: String?, size: Int): ListPageResult<ServerImage>
}
