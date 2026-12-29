package io.projectmagnest.content.internal

import io.projectmagnest.content.HiddenTrash
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.SetHiddenResult
import io.projectmagnest.content.PlaceInCollection
import io.projectmagnest.content.RunningCompression
import io.projectmagnest.content.EstimateResult
import io.projectmagnest.content.CompressActions
import io.projectmagnest.content.TrashedImageResult
import io.projectmagnest.content.TrashSummary
import io.projectmagnest.content.TrashLists
import io.projectmagnest.content.TrashActions
import dev.zacsweers.metro.binding
import kotlin.time.Instant
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageDetailsSource
import io.projectmagnest.content.DeleteSectionResult
import io.projectmagnest.content.MoveImagesResult
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.RestoreSectionResult
import io.projectmagnest.content.SectionEditor
import io.projectmagnest.content.SectionLists
import io.projectmagnest.content.SectionResult
import io.projectmagnest.content.RemoveImagesResult
import io.projectmagnest.content.AddImagesResult
import io.projectmagnest.content.ImageEditor
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.CollectionLists
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.EditAction
import io.projectmagnest.content.EditActions
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.EditNotice
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.RestoreCollectionResult
import io.projectmagnest.content.ShownNotice
import io.projectmagnest.content.di.ContentScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<EditActions>())
@ContributesBinding(AppScope::class, binding = binding<TrashActions>())
@ContributesBinding(AppScope::class, binding = binding<CompressActions>())
class DefaultEditActions internal constructor(
    private val images: ImageEditor,
    private val collections: CollectionEditor,
    private val lists: CollectionLists,
    private val sections: SectionEditor,
    private val sectionLists: SectionLists,
    private val details: ImageDetailsSource,
    private val trash: TrashEditor,
    private val trashLists: TrashLists,
    private val compressor: Compressor,
    private val runs: CompressionRuns,
    private val session: ContentSession,
    @param:ContentScope private val scope: CoroutineScope,
) : EditActions, TrashActions, CompressActions {

    private val mNotice = MutableStateFlow<ShownNotice?>(null)
    override val editNotice: StateFlow<ShownNotice?> = mNotice.asStateFlow()

    private val numbers = MutableStateFlow(0L)

    init {
        // It names what belongs to the user who made the change.
        scope.launch { session.source.map { it?.owner }.distinctUntilChanged().collect { mNotice.value = null } }
        scope.launch { runs.follow { show(EditNotice.ImagesCompressed(it)) } }
    }

    override suspend fun moveCollectionToTrash(id: String, name: String, hidden: HiddenTrash?): Boolean =
        scope.finish { trashCollection(EditAction.TrashCollection(id, name, hidden)) }

    override suspend fun setCollectionHidden(collection: NamedCollection, isHidden: Boolean, isEmpty: Boolean): Boolean =
        scope.finish { setHidden(EditAction.SetHidden(collection, isHidden, isEmpty)) }

    override suspend fun removeSection(collectionId: String, section: NamedSection): Boolean =
        scope.finish { delete(EditAction.DeleteSection(collectionId, section)) }

    override suspend fun moveImagesToTrash(ids: List<String>, inCollections: Int?, onProgress: (Int) -> Unit) = scope.finish {
        // Before they are in the trash: afterwards nobody can tell.
        val count = inCollections ?: images.countInCollections(ids) ?: 0
        trashImages(EditAction.TrashImages(ids, count), onProgress)
    }

    override suspend fun addImages(ids: List<String>, collections: List<NamedCollection>, onProgress: (Int) -> Unit) =
        scope.finish { add(EditAction.AddImages(ids, collections), onProgress) }

    override suspend fun takeOutImages(ids: List<String>, collection: NamedCollection, onProgress: (Int) -> Unit) =
        scope.finish { takeOut(EditAction.TakeOutImages(ids, collection), onProgress = onProgress) }

    override suspend fun moveToSection(
        ids: List<String>,
        collection: NamedCollection,
        to: NamedSection?,
        from: String?,
        onProgress: (Int) -> Unit,
    ) = scope.finish { move(EditAction.MoveImages(ids, collection, to, from), onProgress = onProgress) }

    override suspend fun bringBackImages(ids: List<String>, onProgress: (Int) -> Unit) = scope.finish {
        val only = ids.singleOrNull() ?: return@finish restoreImages(ids, onProgress)
        // Before it is restored: afterwards it is an image like any other.
        val where = (trashLists.image(only) as? TrashedImageResult.Loaded)?.details?.collections?.map { it.name }
        restoreImages(ids, onProgress, where)
    }

    override suspend fun bringBackCollection(id: String, name: String): Boolean = scope.finish { restore(id, name) }

    override suspend fun deleteImages(ids: List<String>, onProgress: (Int) -> Unit) =
        scope.finish { deleteForGood(EditAction.DeleteImages(ids), onProgress) }

    override suspend fun deleteCollection(id: String, name: String): Boolean = scope.finish {
        concludes(EditAction.DeleteCollection(id, name), trash.deleteCollection(id), EditNotice.CollectionDeleted(name))
    }

    override suspend fun emptyTrash(summary: TrashSummary, known: Set<String>): Boolean = scope.finish {
        concludes(EditAction.EmptyTrash(summary, known), trash.empty(known), EditNotice.TrashEmptied(summary))
    }

    override suspend fun estimateCompression(ids: List<String>): EstimateResult = compressor.estimate(ids)

    override val running: StateFlow<RunningCompression?> = runs.running

    override suspend fun compressImage(id: String): Boolean = scope.finish { compressOne(id) is CompressOutcome.Done }

    private suspend fun compressOne(id: String): CompressOutcome {
        val outcome = compressor.compress(id)
        when (outcome) {
            is CompressOutcome.Done -> show(EditNotice.ImageCompressed(id, outcome.freedBytes))
            is CompressOutcome.Left -> show(EditNotice.ImageNotCompressed(id, outcome.reason))
            is CompressOutcome.Failed -> notDone(EditAction.CompressImage(id), outcome.reason)
        }
        return outcome
    }

    override suspend fun compressImages(ids: List<String>, originals: Int, onProgress: (Int) -> Unit): Set<String> = scope.finish {
        val only = ids.singleOrNull() ?: return@finish startCompressing(ids, originals, onProgress)
        if (compressOne(only) is CompressOutcome.Failed) emptySet() else setOf(only)
    }

    private suspend fun startCompressing(ids: List<String>, originals: Int, onProgress: (Int) -> Unit): Set<String> {
        var before = emptySet<String>()
        val groups = runs.together {
            inGroups(ids, onProgress) { group ->
                when (val result = runs.start(group)) {
                    StartResult.Started -> null
                    is StartResult.Failed -> result.reason.also { before = result.before }
                }
            }
        }
        val reason = groups.reason
        when {
            reason == null -> show(EditNotice.ImagesCompressing(originals))
            groups.isPartlyDone -> show(EditNotice.ImagesCompressing(groups.done.size, ids.size))
            else -> notDone(EditAction.CompressImages(groups.failed, before), reason)
        }
        return groups.done.toSet()
    }

    override fun onNoticeAction(number: Long) {
        val shown = mNotice.value?.takeIf { it.number == number } ?: return
        onNoticeSeen(number)
        scope.launch {
            when (val notice = shown.notice) {
                is EditNotice.CollectionTrashed -> restore(notice.id, notice.name)
                is EditNotice.CollectionHidden -> setHidden(EditAction.SetHidden(notice.collection, isHidden = false))
                is EditNotice.SectionDeleted -> restore(EditAction.RestoreSection(notice.collectionId, notice.section))
                is EditNotice.ImagesTrashed -> restoreImages(notice.ids)
                is EditNotice.NotDone -> perform(notice.action)
                is EditNotice.ImagesTakenOut -> putBack(notice.collection, notice.places)
                is EditNotice.ImagesMoved -> moveBack(EditAction.MoveImagesBack(notice.collection, notice.before, notice.to?.id))
                is EditNotice.ImagesMovedBack, is EditNotice.CollectionShown -> Unit
                is EditNotice.CollectionRestored, is EditNotice.SectionRestored, is EditNotice.ImagesRestored -> Unit
                is EditNotice.ImagesAdded, is EditNotice.ImagesPutBack -> Unit
                is EditNotice.ImageBroughtBack, is EditNotice.ImagesDeleted -> Unit
                is EditNotice.CollectionDeleted, is EditNotice.TrashEmptied -> Unit
                is EditNotice.ImageCompressed, is EditNotice.ImageNotCompressed -> Unit
                is EditNotice.ImagesCompressing, is EditNotice.ImagesCompressed -> Unit
            }
        }
    }

    override fun onNoticeSeen(number: Long) = mNotice.update { if (it?.number == number) null else it }

    private fun show(notice: EditNotice) {
        numbers.update { it + 1 }
        mNotice.value = ShownNotice(numbers.value, notice)
    }

    private suspend fun perform(action: EditAction) {
        when (action) {
            is EditAction.TrashCollection -> trashCollection(action)
            is EditAction.RestoreCollection -> restore(action.id, action.name)
            is EditAction.SetHidden -> setHidden(action)
            is EditAction.DeleteSection -> delete(action)
            is EditAction.RestoreSection -> restore(action)
            is EditAction.TrashImages -> trashImages(action)
            is EditAction.RestoreImages -> restoreImages(action.ids)
            is EditAction.AddImages -> add(action)
            is EditAction.TakeOutImages -> takeOut(action)
            is EditAction.PutBackImages -> putBack(action.collection, action.places)
            is EditAction.MoveImages -> move(action)
            is EditAction.MoveImagesBack -> moveBack(action)
            // Only after another question on the screen.
            is EditAction.DeleteImages, is EditAction.DeleteCollection, is EditAction.EmptyTrash -> Unit
            is EditAction.CompressImage, is EditAction.CompressImages -> Unit
        }
    }

    /** Tells how it went. Returns whether it is done. */
    private fun concludes(action: EditAction, failure: EditFailure?, done: EditNotice): Boolean {
        if (failure == null) show(done) else notDone(action, failure)
        return failure == null
    }

    private suspend fun deleteForGood(action: EditAction.DeleteImages, onProgress: (Int) -> Unit): Set<String> {
        val groups = inGroups(action.ids, onProgress) { trash.deleteImages(it) }
        val reason = groups.reason
        if (reason == null || groups.isPartlyDone) {
            show(EditNotice.ImagesDeleted(groups.done.size, action.asked))
        } else {
            notDone(action.copy(ids = groups.failed, done = groups.done.size), reason)
        }
        return groups.done.toSet()
    }

    /** @param failed what is still to be done, or only the group whose outcome is not known. */
    private class Groups(val done: List<String>, val failed: List<String>, val reason: EditFailure?) {
        /** Some are done, the others certainly not: that is said, and the user still has them selected. */
        val isPartlyDone get() = done.isNotEmpty() && reason?.isKnown != false
    }

    private suspend fun inGroups(ids: List<String>, onProgress: (Int) -> Unit, change: suspend (List<String>) -> EditFailure?): Groups {
        var count = 0
        for (group in ids.chunked(EditActions.IMAGES_AT_ONCE)) {
            val failure = change(group)
            if (failure != null) return Groups(ids.take(count), if (failure.isKnown) ids.drop(count) else group, failure)
            count += group.size
            onProgress(count)
        }
        return Groups(ids, emptyList(), null)
    }

    private suspend fun trashImages(action: EditAction.TrashImages, onProgress: (Int) -> Unit = {}): Set<String> {
        val groups = inGroups(action.ids, onProgress) { images.trash(it) }
        val done = action.done + groups.done
        val reason = groups.reason
        if (reason == null || (done.isNotEmpty() && reason.isKnown)) {
            show(EditNotice.ImagesTrashed(done, action.inCollections, action.asked))
        } else {
            notDone(action.copy(ids = groups.failed, done = done), reason)
        }
        return done.toSet()
    }

    /** @param where the collections the only image returns to, when that is worth telling. */
    private suspend fun restoreImages(ids: List<String>, onProgress: (Int) -> Unit = {}, where: List<String>? = null): Set<String> {
        val groups = inGroups(ids, onProgress) { images.restore(it) }
        val reason = groups.reason
        when {
            reason == null && where != null -> show(EditNotice.ImageBroughtBack(ids.single(), where))
            reason == null -> show(EditNotice.ImagesRestored(ids))
            groups.isPartlyDone -> show(EditNotice.ImagesRestored(groups.done, ids.size))
            else -> notDone(EditAction.RestoreImages(ids.drop(groups.done.size)), reason)
        }
        return groups.done.toSet()
    }

    private suspend fun add(action: EditAction.AddImages, onProgress: (Int) -> Unit = {}): Set<String> {
        val missing = mutableSetOf<String>()
        val groups = inGroups(action.ids, onProgress) { group ->
            action.collections.firstNotNullOfOrNull { collection ->
                when (val result = collections.addImages(collection.id, group.associateWith { null })) {
                    is AddImagesResult.Added -> null.also { missing += result.missing }
                    is AddImagesResult.Failed -> result.reason
                }
            }
        }
        val reason = groups.reason
        if (reason == null || groups.isPartlyDone) {
            show(EditNotice.ImagesAdded((groups.done - missing).size, action.collections, action.ids.size, missing.size))
        } else {
            notDone(action.copy(ids = groups.failed), reason)
        }
        return groups.done.toSet()
    }

    /** @param wasDone an earlier request took them out, so this answer does not name them. */
    private suspend fun takeOut(action: EditAction.TakeOutImages, wasDone: Boolean = false, onProgress: (Int) -> Unit = {}): Set<String> {
        val places = mutableMapOf<String, PlaceInCollection?>()
        if (wasDone) action.ids.associateWithTo(places) { null }
        val groups = inGroups(action.ids, onProgress) { group ->
            when (val result = collections.removeFromCollection(action.collection.id, group)) {
                is RemoveImagesResult.Removed -> null.also { places += result.places }
                is RemoveImagesResult.Failed -> result.reason
            }
        }
        val reason = groups.reason
        if (reason == null || groups.isPartlyDone) {
            show(EditNotice.ImagesTakenOut(action.collection, groups.done.size, places, action.ids.size))
        } else {
            notDone(action.copy(ids = groups.failed), reason)
        }
        return groups.done.toSet()
    }

    private suspend fun putBack(collection: NamedCollection, places: Map<String, PlaceInCollection?>) {
        val groups = inGroups(places.keys.toList(), {}) { group ->
            (collections.addImages(collection.id, group.associateWith { places[it] }) as? AddImagesResult.Failed)?.reason
        }
        val reason = groups.reason
        if (reason == null) {
            show(EditNotice.ImagesPutBack(collection, places.size))
        } else {
            notDone(EditAction.PutBackImages(collection, places - groups.done.toSet()), reason)
        }
    }

    /** @param wasDone see [takeOut]. */
    private suspend fun move(action: EditAction.MoveImages, wasDone: Boolean = false, onProgress: (Int) -> Unit = {}): Set<String> {
        val before = mutableMapOf<String, String?>()
        val groups = inGroups(action.ids, onProgress) { group ->
            val places = group.associateWith { action.to?.id }
            when (val result = sections.moveToSections(action.collection.id, places, action.from, wasDone)) {
                is MoveImagesResult.Moved -> null.also { before += result.before }
                is MoveImagesResult.Failed -> result.reason
            }
        }
        val reason = groups.reason
        if (reason == null || groups.isPartlyDone) {
            val missing = groups.done.size - before.size
            show(EditNotice.ImagesMoved(action.collection, action.to, before, action.ids.size, missing))
        } else {
            notDone(action.copy(ids = groups.failed), reason)
        }
        return groups.done.toSet()
    }

    /** A section that was deleted meanwhile would have left its images in none: that is where they go then. */
    private suspend fun moveBack(action: EditAction.MoveImagesBack) {
        var goneSections = emptySet<String>()
        val groups = inGroups(action.places.keys.toList(), {}) { group ->
            suspend fun send() = sections.moveToSections(
                action.collection.id,
                group.associateWith { id -> action.places[id]?.takeIf { it !in goneSections } },
                action.from,
            )
            var result = send()
            if ((result as? MoveImagesResult.Failed)?.reason?.failure == ListFailure.SectionGone) {
                goneSections = action.places.values.filterNotNull().distinct().filterTo(HashSet()) {
                    sectionExists(action.collection.id, it) == false
                }
                if (goneSections.isNotEmpty()) result = send()
            }
            (result as? MoveImagesResult.Failed)?.reason
        }
        val reason = groups.reason
        if (reason == null) {
            show(EditNotice.ImagesMovedBack(action.places.keys.toList(), goneSections.isNotEmpty()))
        } else {
            notDone(action.copy(places = action.places - groups.done.toSet()), reason)
        }
    }

    private suspend fun trashCollection(action: EditAction.TrashCollection): Boolean {
        val failure = send(action)
        when {
            failure == null -> show(action.done())
            // The screen says that it does not exist any more.
            failure.failure == ListFailure.Gone -> Unit
            else -> notDone(action, failure)
        }
        return failure == null
    }

    private suspend fun send(action: EditAction.TrashCollection) =
        collections.trashCollection(action.id, withImages = action.hidden?.withImages == true)

    private fun EditAction.TrashCollection.done() = EditNotice.CollectionTrashed(id, name, hidden)

    private suspend fun setHidden(action: EditAction.SetHidden): Boolean =
        when (val result = collections.setHidden(action.collection.id, action.isHidden)) {
            is SetHiddenResult.Done -> true.also { show(action.done(result.images.takeIf { !action.isEmpty })) }
            // The screen says that it does not exist any more.
            is SetHiddenResult.Failed -> false.also { if (result.reason.failure != ListFailure.Gone) notDone(action, result.reason) }
        }

    private fun EditAction.SetHidden.done(images: Long?) =
        if (isHidden) EditNotice.CollectionHidden(collection, images) else EditNotice.CollectionShown(collection.name, images)

    private suspend fun restore(id: String, name: String): Boolean = when (val result = collections.restoreCollection(id)) {
        is RestoreCollectionResult.Restored -> true.also { show(EditNotice.CollectionRestored(result.collection.name, name)) }
        is RestoreCollectionResult.Failed -> false.also { notDone(EditAction.RestoreCollection(id, name), result.reason) }
    }

    private suspend fun delete(action: EditAction.DeleteSection): Boolean =
        when (val result = sections.deleteSection(action.collectionId, action.section.id)) {
            is DeleteSectionResult.Deleted ->
                true.also { show(EditNotice.SectionDeleted(action.collectionId, action.section, result.imagesBack)) }
            is DeleteSectionResult.Failed -> false.also {
                // The screen shows what is gone.
                val isGone = result.reason.failure == ListFailure.SectionGone || result.reason.failure == ListFailure.Gone
                if (!isGone) notDone(action, result.reason)
            }
        }

    private suspend fun restore(action: EditAction.RestoreSection) {
        when (val result = sections.restoreSection(action.collectionId, action.section.id)) {
            is RestoreSectionResult.Restored -> show(EditNotice.SectionRestored(result.section.name, action.section.name))
            is RestoreSectionResult.Failed -> notDone(action, result.reason)
        }
    }

    private fun notDone(action: EditAction, reason: EditFailure) {
        show(EditNotice.NotDone(action, reason))
        if (!reason.isKnown) scope.launch { findOut(action) }
    }

    /** Looks as soon as the server answers, so that nobody has to guess. */
    private suspend fun findOut(action: EditAction) {
        val owner = session.source.first()?.owner
        while (session.source.first()?.owner == owner) {
            session.contact.first { !it.isLost }
            val isDone = isDone(action)
            if (isDone == null) {
                delay(LOOK_AGAIN)
                continue
            }
            when {
                !isDone && action is EditAction.TrashImages && action.done.isNotEmpty() ->
                    show(EditNotice.ImagesTrashed(action.done, action.inCollections, action.asked))
                !isDone && action is EditAction.DeleteImages && action.done > 0 -> show(EditNotice.ImagesDeleted(action.done, action.asked))
                !isDone -> show(EditNotice.NotDone(action, StillOpen))
                // Not sent again: somebody may have restored one of them meanwhile.
                action is EditAction.DeleteImages -> {
                    trash.onErased(action.ids)
                    show(EditNotice.ImagesDeleted(action.done + action.ids.size, action.asked))
                }
                action is EditAction.DeleteCollection -> {
                    trash.onErased(listOf(action.id))
                    show(EditNotice.CollectionDeleted(action.name))
                }
                action is EditAction.EmptyTrash -> {
                    trash.onErased(action.known)
                    show(EditNotice.TrashEmptied(action.summary))
                }
                action is EditAction.CompressImage -> {
                    compressor.onCompressed(action.id)
                    show(EditNotice.ImageCompressed(action.id, freedBytes = null))
                }
                action is EditAction.CompressImages ->
                    if (!runs.isToldSince(action.before)) show(EditNotice.ImagesCompressing(count = null))
                action is EditAction.TrashCollection -> {
                    // Asks once more, which tells every list.
                    send(action)
                    show(action.done())
                }
                action is EditAction.SetHidden -> {
                    // Asks once more, which tells every list. That answer counts 0 images.
                    collections.setHidden(action.collection.id, action.isHidden)
                    show(action.done(images = null))
                }
                action is EditAction.DeleteSection -> {
                    // Asks once more, which tells every list.
                    sections.deleteSection(action.collectionId, action.section.id)
                    show(EditNotice.SectionDeleted(action.collectionId, action.section, imagesBack = null))
                }
                action is EditAction.TakeOutImages -> takeOut(action, wasDone = true)
                action is EditAction.MoveImages -> move(action, wasDone = true)
                action is EditAction.MoveImagesBack && action.places.size > EditActions.IMAGES_AT_ONCE -> {
                    val sent = action.places.entries.take(EditActions.IMAGES_AT_ONCE).associate { it.key to it.value }
                    sections.moveToSections(action.collection.id, sent, action.from, wasDone = true)
                    show(EditNotice.NotDone(action.copy(places = action.places - sent.keys), StillOpen))
                }
                // Only the first group was sent. Nothing is changed later by itself: the user is asked about the others.
                action is EditAction.RestoreImages && action.ids.size > EditActions.IMAGES_AT_ONCE -> {
                    images.restore(action.ids.take(EditActions.IMAGES_AT_ONCE))
                    show(EditNotice.NotDone(EditAction.RestoreImages(action.ids.drop(EditActions.IMAGES_AT_ONCE)), StillOpen))
                }
                action is EditAction.PutBackImages && action.places.size > EditActions.IMAGES_AT_ONCE -> {
                    val sent = action.places.entries.take(EditActions.IMAGES_AT_ONCE).associate { it.key to it.value }
                    collections.addImages(action.collection.id, sent)
                    show(EditNotice.NotDone(action.copy(places = action.places - sent.keys), StillOpen))
                }
                // The server ignores what is done already, and every list is told.
                else -> perform(action)
            }
            return
        }
    }

    /** `null` when the server cannot be asked. */
    private suspend fun isDone(action: EditAction): Boolean? = when (action) {
        is EditAction.TrashCollection -> exists(action.id)?.not()
        is EditAction.RestoreCollection -> exists(action.id)
        is EditAction.SetHidden -> isHidden(action.collection.id)?.let { it == action.isHidden }
        is EditAction.DeleteSection -> sectionExists(action.collectionId, action.section.id)?.not()
        is EditAction.RestoreSection -> sectionExists(action.collectionId, action.section.id)
        // A group is sent together: one image tells it for all.
        is EditAction.TrashImages -> images.isInTrash(action.ids.first())
        is EditAction.RestoreImages -> images.isInTrash(action.ids.first())?.not()
        is EditAction.AddImages -> collectionsOf(action.ids.first())?.containsAll(action.collections.map { it.id })
        is EditAction.TakeOutImages -> collectionsOf(action.ids.first())?.let { action.collection.id !in it }
        is EditAction.PutBackImages -> collectionsOf(action.places.keys.first())?.contains(action.collection.id)
        is EditAction.MoveImages -> isInSection(action.ids.first(), action.collection.id, action.to?.id)
        is EditAction.MoveImagesBack ->
            action.places.entries.first().let { (image, section) -> isInSection(image, action.collection.id, section) }
        is EditAction.DeleteImages -> images.isInTrash(action.ids.first())?.not()
        is EditAction.DeleteCollection -> trash.isCollectionInTrash(action.id)?.not()
        is EditAction.EmptyTrash -> trash.isEmpty()
        is EditAction.CompressImage -> compressor.isCompressed(action.id)
        is EditAction.CompressImages -> runs.isStarted(action.ids, action.before)
    }

    private suspend fun collectionsOf(imageId: String): Set<String>? = when (val result = details.details(imageId, grid = null)) {
        is ImageDetailsResult.Loaded -> result.details.collections.keys
        is ImageDetailsResult.Failed -> if (result.failure == ListFailure.Gone) emptySet() else null
    }

    /** @param section `null` for none. */
    private suspend fun isInSection(imageId: String, collectionId: String, section: String?): Boolean? =
        when (val result = details.details(imageId, grid = null)) {
            is ImageDetailsResult.Loaded ->
                collectionId in result.details.collections && result.details.sections[collectionId]?.id == section
            is ImageDetailsResult.Failed -> if (result.failure == ListFailure.Gone) false else null
        }

    private suspend fun exists(collectionId: String): Boolean? = when (val result = lists.entry(collectionId)) {
        is CollectionEntryResult.Loaded -> true
        is CollectionEntryResult.Failed -> if (result.failure == ListFailure.Gone) false else null
    }

    /** `false` also for one that is gone: then it hides nothing. */
    private suspend fun isHidden(collectionId: String): Boolean? = when (val result = lists.entry(collectionId)) {
        is CollectionEntryResult.Loaded -> (result.entry as CollectionEntry.Collection).isHidden
        is CollectionEntryResult.Failed -> if (result.failure == ListFailure.Gone) false else null
    }

    private suspend fun sectionExists(collectionId: String, id: String): Boolean? =
        when (val result = sectionLists.section(collectionId, id)) {
            is SectionResult.Loaded -> true
            is SectionResult.Failed -> if (result.failure == ListFailure.SectionGone || result.failure == ListFailure.Gone) false else null
        }

    private companion object {
        val LOOK_AGAIN = 5.seconds
        val StillOpen = EditFailure(ListFailure.Unavailable)
    }
}
