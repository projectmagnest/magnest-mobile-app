package io.projectmagnest.content

import kotlin.time.Instant

/** @param days how long this server keeps things in the trash. */
data class TrashSummary(val days: Int, val images: Int, val collections: Int) {
    val isEmpty: Boolean get() = images == 0 && collections == 0
}

/** @param purgeAt when it is deleted for good. */
data class TrashedImage(val image: ServerImage, val deletedAt: Instant, val purgeAt: Instant)

/**
 * @param imageCount its images outside of the trash; [newestImages] are a few of them.
 * @param imagesTrashedWithIt they come back together with it.
 */
data class TrashedCollection(
    val id: String,
    val name: String,
    val imageCount: Int,
    val newestImages: List<String>,
    val deletedAt: Instant,
    val purgeAt: Instant,
    val isHidden: Boolean = false,
    val imagesTrashedWithIt: Int = 0,
)

/** @param collections where it returns to; those in the trash are left out. */
data class TrashedImageDetails(val trashed: TrashedImage, val size: Long, val collections: List<NamedCollection>)

sealed interface TrashedImageResult {
    data class Loaded(val details: TrashedImageDetails) : TrashedImageResult

    /** @param failure `Gone`: it is not in the trash any more. */
    data class Failed(val failure: ListFailure) : TrashedImageResult
}

/** What is in the user's trash, last deleted first. Nothing of it is kept on the phone. */
interface TrashLists {
    /** `null` when the server cannot be asked. */
    suspend fun summary(): TrashSummary?
    suspend fun images(cursor: String?, size: Int): ListPageResult<TrashedImage>
    suspend fun collections(cursor: String?, size: Int): ListPageResult<TrashedCollection>
    suspend fun image(id: String): TrashedImageResult
}

/**
 * Out of the trash, back or for good. Like [EditActions], whose notices tell how it went: it goes on when the screen is closed.
 *
 * Nothing here asks the user first; the screen does.
 */
interface TrashActions {
    /** Returns the images it is done for. */
    suspend fun bringBackImages(ids: List<String>, onProgress: (Int) -> Unit = {}): Set<String>
    suspend fun bringBackCollection(id: String, name: String): Boolean

    /** Returns the images it is done for. */
    suspend fun deleteImages(ids: List<String>, onProgress: (Int) -> Unit = {}): Set<String>

    /** Its images stay. */
    suspend fun deleteCollection(id: String, name: String): Boolean

    /** @param known what the screen shows: it is gone everywhere at once. */
    suspend fun emptyTrash(summary: TrashSummary, known: Set<String>): Boolean
}
