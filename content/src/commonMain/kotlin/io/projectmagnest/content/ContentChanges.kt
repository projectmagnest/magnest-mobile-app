package io.projectmagnest.content

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * What is different from the lists that were loaded before. Every screen lays it over its list, so all of them show the same at once.
 *
 * @param times how often this phone changed something. Every new time, all lists are loaded again (see [ContentSession.contact]).
 * @param gone images, collections and sections that are in the trash or deleted.
 * @param outOfTrash images and collections that were restored or deleted for good: a list of the trash leaves them out.
 * @param compressed images whose original does not exist any more.
 * @param left images that are no longer in one grid, but still in others.
 * @param placed the section each image was moved to, by its collection; `null` for none. An image is in one place of a collection only, so every
 *   other grid of that collection leaves it out.
 * @param titles new titles of images; `null` when it was taken away.
 * @param outdated when the files of images on the phone became outdated; [allOutdated] is about every image.
 * @param libraryTurns how often this phone changed which images the library shows. A list from before may show hidden ones.
 * @param clock counts everything that was learned, and [learned] says when it was, by the id it is about.
 */
data class ChangedContent(
    val times: Int = 0,
    val gone: Set<String> = emptySet(),
    val outOfTrash: Set<String> = emptySet(),
    val compressed: Set<String> = emptySet(),
    val left: Map<ImageGrid, Set<String>> = emptyMap(),
    val placed: Map<String, Map<String, String?>> = emptyMap(),
    val titles: Map<String, String?> = emptyMap(),
    val libraryTurns: Int = 0,
    internal val outdated: Map<String, Long> = emptyMap(),
    internal val allOutdated: Long = 0,
    internal val clock: Long = 0,
    internal val learned: Map<String, Long> = emptyMap(),
) {
    /** The images of a list of [grid] as they are now. */
    fun applyTo(images: List<ServerImage>, grid: ImageGrid): List<ServerImage> {
        val isIn = membership(grid)
        return images.filter { isIn(it.id) }.map(::applyTo)
    }

    /** Those of [ids] that are no longer in [grid]. */
    fun missing(ids: Set<String>, grid: ImageGrid): Set<String> = ids.filterNotTo(mutableSetOf(), membership(grid))

    private fun membership(grid: ImageGrid): (String) -> Boolean {
        val missing = left[grid].orEmpty()
        // Whoever left the collection is in none of its sections either.
        val missingInAll = grid.collectionId?.let { left[ImageGrid.Collection(it)] }.orEmpty()
        val places = if (grid.isPartOfCollection) placed[grid.collectionId].orEmpty() else emptyMap()
        val here = (grid as? ImageGrid.Section)?.id
        return { id -> id !in gone && id !in missing && id !in missingInAll && (id !in places || places[id] == here) }
    }

    fun applyTo(image: ServerImage): ServerImage = if (image.id in titles) image.copy(title = titles[image.id]) else image
}

/**
 * The one place where a change becomes known: made on this phone and confirmed by the server, or made elsewhere and noticed by one screen.
 *
 * An answer to a request that started before a change may arrive after it and know nothing of it. So whoever loads takes a [mark] first and
 * hands it back with what the server listed.
 */
@Inject
@SingleIn(AppScope::class)
class ContentChanges {
    private val mState = MutableStateFlow(ChangedContent())
    val state: StateFlow<ChangedContent> = mState.asStateFlow()

    /** What the phone must not keep any longer: every time only what is gone since the last time, first all of it. */
    val leaving: Flow<Set<String>> = flow {
        var before = emptySet<String>()
        state.map { it.gone }.distinctUntilChanged().collect { now ->
            val new = now - before
            before = now
            if (new.isNotEmpty()) emit(new)
        }
    }

    /** Images whose files on the phone may not be the server's any more; `null`: any image. */
    val outdatedFiles: Flow<Set<String>?> = flow {
        var seen = 0L
        state.map { it.outdated to it.allOutdated }.distinctUntilChanged().collect { (images, all) ->
            val before = seen
            seen = maxOf(all, images.values.maxOrNull() ?: 0)
            val new = images.filterValues { it > before }.keys
            if (all > before) {
                emit(null)
            } else if (new.isNotEmpty()) {
                emit(new)
            }
        }
    }

    /** Take it before a request. */
    fun mark(): Long = mState.value.clock

    /** One screen noticed that it is deleted on the server. Nothing is loaded again: every list leaves it out. */
    fun onGone(id: String) = mState.update { if (id in it.gone) it else it.learn(listOf(id)).copy(gone = it.gone + id) }

    /** This phone moved them to the trash, or deleted them. */
    fun onRemoved(ids: Collection<String>) = change(ids) { copy(gone = gone + ids, outOfTrash = outOfTrash - ids.toSet()) }

    /** They were taken out of the trash. */
    fun onRestored(ids: Collection<String>) = change(ids) { copy(gone = gone - ids.toSet(), outOfTrash = outOfTrash + ids) }

    /** They were in the trash and are deleted for good. */
    fun onErased(ids: Collection<String>) = change(ids) { copy(gone = gone + ids, outOfTrash = outOfTrash + ids) }

    /** The server listed them in the trash. @param since the [mark] from before the request. */
    fun onListedInTrash(ids: Collection<String>, since: Long) =
        mState.update { state -> state.copy(outOfTrash = state.outOfTrash - ids.filter { state.isOlder(it, since) }.toSet()) }

    /** They are no longer in [grid]. */
    fun onLeft(grid: ImageGrid, ids: Collection<String>) = change(ids) { copy(left = left + (grid to left[grid].orEmpty() + ids)) }

    /** They are in [grid] (again). */
    fun onEntered(
        grid: ImageGrid,
        ids: Collection<String>,
    ) = change(ids) { copy(left = left + (grid to left[grid].orEmpty() - ids.toSet())) }

    /** They are in the collection now, and therefore no longer in Unsorted. */
    fun onAdded(collectionId: String, ids: Collection<String>) = change(ids) {
        val grid = ImageGrid.Collection(collectionId)
        copy(left = left + (grid to left[grid].orEmpty() - ids.toSet()) + (ImageGrid.Unsorted to left[ImageGrid.Unsorted].orEmpty() + ids))
            // Where in the collection, the server will list.
            .forgetPlaces(collectionId, ids)
    }

    /** They are in these sections of the collection now; `null`: in none. */
    fun onPlaced(collectionId: String, sections: Map<String, String?>) =
        change(sections.keys) { copy(placed = placed + (collectionId to placed[collectionId].orEmpty() + sections)) }

    private fun ChangedContent.forgetPlaces(collectionId: String, ids: Collection<String>): ChangedContent {
        val places = placed[collectionId] ?: return this
        return copy(placed = placed + (collectionId to places - ids.toSet()))
    }

    /** Its images are in no section now. Which ones these are, the server lists. */
    fun onSectionDeleted(collectionId: String, id: String) = change(listOf(id)) { copy(gone = gone + id).forgetPlacesIn(collectionId, id) }

    /** It is back, and those of its images that were in no section meanwhile are in it again. */
    fun onSectionRestored(collectionId: String, id: String) =
        change(listOf(id)) { copy(gone = gone - id).forgetPlacesIn(collectionId, section = null) }

    private fun ChangedContent.forgetPlacesIn(collectionId: String, section: String?) =
        forgetPlaces(collectionId, placed[collectionId].orEmpty().filterValues { it == section }.keys)

    /** They were taken out of the collection. Whether they are in Unsorted now, only the server knows. */
    fun onTakenOut(collectionId: String, ids: Collection<String>) = onLeft(ImageGrid.Collection(collectionId), ids)

    fun onRetitled(id: String, title: String?) = change(listOf(id)) { copy(titles = titles + (id to title)) }

    /** The server replaced their files. */
    fun onCompressed(ids: Collection<String>) = change(ids) { copy(compressed = compressed + ids).outdate(ids) }

    /** The server may have replaced their files or moved them to the trash, or will soon; `null`: those of any image. Nothing is loaded again by this alone. */
    fun onFilesOutdated(ids: Collection<String>?) = mState.update { it.copy(clock = it.clock + 1).outdate(ids) }

    private fun ChangedContent.outdate(ids: Collection<String>?) =
        if (ids == null) copy(allOutdated = clock) else copy(outdated = outdated + ids.associateWith { clock })

    /** Something else changed that only the server can tell, such as a name, a number or an order. */
    fun onChanged() = change(emptyList()) { this }

    /** Images may have left the library or come back; which ones, only the server knows. */
    internal fun onLibraryChanged() = mState.update { it.copy(libraryTurns = it.libraryTurns + 1) }

    /** The server listed these images. @param since the [mark] from before the request. */
    fun onListed(images: List<ServerImage>, grid: ImageGrid?, since: Long) = mState.update { state ->
        val current = images.filter { state.isOlder(it.id, since) }
        val ids = current.mapTo(HashSet()) { it.id }
        val grids = listOfNotNull(grid, grid?.collectionId?.let(ImageGrid::Collection)).filter { it in state.left }
        val inCollection = grid?.takeIf { it.isPartOfCollection }?.collectionId
        state.copy(
            gone = state.gone - ids,
            left = state.left + grids.associateWith { state.left.getValue(it) - ids },
            placed = if (inCollection == null) state.placed else state.forgetPlaces(inCollection, ids).placed,
            // Not dropped: another list on the phone may still have the old title.
            titles = state.titles + current.filter { it.id in state.titles }.associate { it.id to it.title },
        )
    }

    /** The server listed these collections or sections. @param since the [mark] from before the request. */
    fun onListed(collections: Collection<String>, since: Long) =
        mState.update { state -> state.copy(gone = state.gone - collections.filter { state.isOlder(it, since) }.toSet()) }

    private fun change(ids: Collection<String>, apply: ChangedContent.() -> ChangedContent) =
        mState.update { it.learn(ids).apply().copy(times = it.times + 1) }

    private fun ChangedContent.learn(ids: Collection<String>) = copy(clock = clock + 1, learned = learned + ids.associateWith { clock + 1 })

    private fun ChangedContent.isOlder(id: String, mark: Long) = (learned[id] ?: 0) <= mark
}

/** Not the whole collection. */
private val ImageGrid.isPartOfCollection get() = this is ImageGrid.Section || this is ImageGrid.OutsideSections
