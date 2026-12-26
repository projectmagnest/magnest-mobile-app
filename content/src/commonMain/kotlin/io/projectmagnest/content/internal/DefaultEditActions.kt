package io.projectmagnest.content.internal

import kotlin.time.Instant
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageDetailsSource
import io.projectmagnest.content.NamedCollection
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
@ContributesBinding(AppScope::class)
class DefaultEditActions internal constructor(
    private val images: ImageEditor,
    private val collections: CollectionEditor,
    private val lists: CollectionLists,
    private val details: ImageDetailsSource,
    private val session: ContentSession,
    @param:ContentScope private val scope: CoroutineScope,
) : EditActions {

    private val mNotice = MutableStateFlow<ShownNotice?>(null)
    override val editNotice: StateFlow<ShownNotice?> = mNotice.asStateFlow()

    private val numbers = MutableStateFlow(0L)

    init {
        // It names what belongs to the user who made the change.
        scope.launch { session.source.map { it?.owner }.distinctUntilChanged().collect { mNotice.value = null } }
    }

    override suspend fun moveCollectionToTrash(id: String, name: String): Boolean = scope.finish { trash(id, name) }

    override suspend fun moveImagesToTrash(ids: List<String>, inCollections: Int?, onProgress: (Int) -> Unit) = scope.finish {
        // Before they are in the trash: afterwards nobody can tell.
        val count = inCollections ?: images.countInCollections(ids) ?: 0
        trashImages(EditAction.TrashImages(ids, count), onProgress)
    }

    override suspend fun addImages(ids: List<String>, collections: List<NamedCollection>, onProgress: (Int) -> Unit) =
        scope.finish { add(EditAction.AddImages(ids, collections), onProgress) }

    override suspend fun takeOutImages(ids: List<String>, collection: NamedCollection, onProgress: (Int) -> Unit) =
        scope.finish { takeOut(EditAction.TakeOutImages(ids, collection), onProgress = onProgress) }

    override fun onNoticeAction(number: Long) {
        val shown = mNotice.value?.takeIf { it.number == number } ?: return
        onNoticeSeen(number)
        scope.launch {
            when (val notice = shown.notice) {
                is EditNotice.CollectionTrashed -> restore(notice.id, notice.name)
                is EditNotice.ImagesTrashed -> restoreImages(notice.ids)
                is EditNotice.NotDone -> perform(notice.action)
                is EditNotice.ImagesTakenOut -> putBack(notice.collection, notice.addedAt)
                is EditNotice.CollectionRestored, is EditNotice.ImagesRestored -> Unit
                is EditNotice.ImagesAdded, is EditNotice.ImagesPutBack -> Unit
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
            is EditAction.TrashCollection -> trash(action.id, action.name)
            is EditAction.RestoreCollection -> restore(action.id, action.name)
            is EditAction.TrashImages -> trashImages(action)
            is EditAction.RestoreImages -> restoreImages(action.ids)
            is EditAction.AddImages -> add(action)
            is EditAction.TakeOutImages -> takeOut(action)
            is EditAction.PutBackImages -> putBack(action.collection, action.addedAt)
        }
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

    private suspend fun restoreImages(ids: List<String>) {
        val groups = inGroups(ids, {}) { images.restore(it) }
        val reason = groups.reason
        if (reason == null) show(EditNotice.ImagesRestored(ids)) else notDone(EditAction.RestoreImages(ids.drop(groups.done.size)), reason)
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
        val addedAt = mutableMapOf<String, Instant?>()
        if (wasDone) action.ids.associateWithTo(addedAt) { null }
        val groups = inGroups(action.ids, onProgress) { group ->
            when (val result = collections.removeFromCollection(action.collection.id, group)) {
                is RemoveImagesResult.Removed -> null.also { addedAt += result.addedAt }
                is RemoveImagesResult.Failed -> result.reason
            }
        }
        val reason = groups.reason
        if (reason == null || groups.isPartlyDone) {
            show(EditNotice.ImagesTakenOut(action.collection, groups.done.size, addedAt, action.ids.size))
        } else {
            notDone(action.copy(ids = groups.failed), reason)
        }
        return groups.done.toSet()
    }

    private suspend fun putBack(collection: NamedCollection, addedAt: Map<String, Instant?>) {
        val groups = inGroups(addedAt.keys.toList(), {}) { group ->
            (collections.addImages(collection.id, group.associateWith { addedAt[it] }) as? AddImagesResult.Failed)?.reason
        }
        val reason = groups.reason
        if (reason == null) {
            show(EditNotice.ImagesPutBack(collection, addedAt.size))
        } else {
            notDone(EditAction.PutBackImages(collection, addedAt - groups.done.toSet()), reason)
        }
    }

    private suspend fun trash(id: String, name: String): Boolean {
        val failure = collections.trashCollection(id)
        when {
            failure == null -> show(EditNotice.CollectionTrashed(id, name))
            // The screen says that it does not exist any more.
            failure.failure == ListFailure.Gone -> Unit
            else -> notDone(EditAction.TrashCollection(id, name), failure)
        }
        return failure == null
    }

    private suspend fun restore(id: String, name: String) = when (val result = collections.restoreCollection(id)) {
        is RestoreCollectionResult.Restored -> show(EditNotice.CollectionRestored(result.collection.name, name))
        is RestoreCollectionResult.Failed -> notDone(EditAction.RestoreCollection(id, name), result.reason)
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
                !isDone -> show(EditNotice.NotDone(action, EditFailure(ListFailure.Unavailable)))
                action is EditAction.TrashCollection -> {
                    // Asks once more, which tells every list.
                    collections.trashCollection(action.id)
                    show(EditNotice.CollectionTrashed(action.id, action.name))
                }
                action is EditAction.TakeOutImages -> takeOut(action, wasDone = true)
                // Only the first group was sent. Nothing is changed later by itself: the user is asked about the others.
                action is EditAction.RestoreImages && action.ids.size > EditActions.IMAGES_AT_ONCE -> {
                    images.restore(action.ids.take(EditActions.IMAGES_AT_ONCE))
                    show(EditNotice.NotDone(EditAction.RestoreImages(action.ids.drop(EditActions.IMAGES_AT_ONCE)), StillOpen))
                }
                action is EditAction.PutBackImages && action.addedAt.size > EditActions.IMAGES_AT_ONCE -> {
                    val sent = action.addedAt.entries.take(EditActions.IMAGES_AT_ONCE).associate { it.key to it.value }
                    collections.addImages(action.collection.id, sent)
                    show(EditNotice.NotDone(action.copy(addedAt = action.addedAt - sent.keys), StillOpen))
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
        // A group is sent together: one image tells it for all.
        is EditAction.TrashImages -> images.isInTrash(action.ids.first())
        is EditAction.RestoreImages -> images.isInTrash(action.ids.first())?.not()
        is EditAction.AddImages -> collectionsOf(action.ids.first())?.containsAll(action.collections.map { it.id })
        is EditAction.TakeOutImages -> collectionsOf(action.ids.first())?.let { action.collection.id !in it }
        is EditAction.PutBackImages -> collectionsOf(action.addedAt.keys.first())?.contains(action.collection.id)
    }

    private suspend fun collectionsOf(imageId: String): Set<String>? = when (val result = details.details(imageId, grid = null)) {
        is ImageDetailsResult.Loaded -> result.details.collections.keys
        is ImageDetailsResult.Failed -> if (result.failure == ListFailure.Gone) emptySet() else null
    }

    private suspend fun exists(collectionId: String): Boolean? = when (val result = lists.entry(collectionId)) {
        is CollectionEntryResult.Loaded -> true
        is CollectionEntryResult.Failed -> if (result.failure == ListFailure.Gone) false else null
    }

    private companion object {
        val LOOK_AGAIN = 5.seconds
        val StillOpen = EditFailure(ListFailure.Unavailable)
    }
}
