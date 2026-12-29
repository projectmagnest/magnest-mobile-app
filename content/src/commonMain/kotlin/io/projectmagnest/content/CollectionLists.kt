package io.projectmagnest.content

/** One line in the list of collections. */
sealed interface CollectionEntry {
    val imageCount: Long

    /** Ids of up to [PREVIEWS] of the newest images, newest first. */
    val newestImages: List<String>

    /** Every image that is in no collection. Always there, always first (CORE-COL-1). */
    data class Unsorted(override val imageCount: Long, override val newestImages: List<String>) : CollectionEntry

    data class Collection(
        val id: String,
        val name: String,
        val description: String?,
        override val imageCount: Long,
        override val newestImages: List<String>,
        /** 0 also when the server knows no sections. */
        val sectionCount: Int = 0,
        /** All of them when the server knows no sections. */
        val imagesOutsideSections: Long = imageCount,
        /** Its images are not in the library, unless another collection shows them (CORE-HID-1). */
        val isHidden: Boolean = false,
    ) : CollectionEntry

    companion object {
        const val PREVIEWS = 4
    }
}

interface CollectionLists {
    /** In the server's order, the collection with the newest addition first. The first page starts with [CollectionEntry.Unsorted]. */
    suspend fun page(cursor: String?, size: Int): ListPageResult<CollectionEntry>

    /** One entry as it is now. @param id `null` for Unsorted. */
    suspend fun entry(id: String?): CollectionEntryResult
}

sealed interface CollectionEntryResult {
    data class Loaded(val entry: CollectionEntry) : CollectionEntryResult
    data class Failed(val failure: ListFailure) : CollectionEntryResult
}
