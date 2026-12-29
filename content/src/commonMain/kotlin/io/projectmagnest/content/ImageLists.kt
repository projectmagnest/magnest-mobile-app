package io.projectmagnest.content

/** A grid of images, in the order the server gives it: the newest first, in a collection by the date an image was added. */
sealed interface ImageGrid {
    data object Library : ImageGrid

    /** Every image that is in no collection. */
    data object Unsorted : ImageGrid

    data class Collection(val id: String) : ImageGrid

    /** The images of a collection in one of its sections. */
    data class Section(override val collectionId: String, val id: String) : ImageGrid

    /** The images of a collection in none of its sections. */
    data class OutsideSections(override val collectionId: String) : ImageGrid

    /** Of the collection whose images these are, or some of them. */
    val collectionId: String? get() = (this as? Collection)?.id
}

interface ImageLists {
    suspend fun page(grid: ImageGrid, cursor: String?, size: Int): ListPageResult<ServerImage>
}
