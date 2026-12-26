package io.projectmagnest.content.internal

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

    override suspend fun moveImagesToTrash(ids: List<String>, inCollections: Int): Boolean =
        scope.finish { trashImages(ids, inCollections) }

    override fun onNoticeAction(number: Long) {
        val shown = mNotice.value?.takeIf { it.number == number } ?: return
        onNoticeSeen(number)
        scope.launch {
            when (val notice = shown.notice) {
                is EditNotice.CollectionTrashed -> restore(notice.id, notice.name)
                is EditNotice.ImagesTrashed -> restoreImages(notice.ids)
                is EditNotice.NotDone -> perform(notice.action)
                is EditNotice.CollectionRestored, is EditNotice.ImagesRestored -> Unit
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
            is EditAction.TrashImages -> trashImages(action.ids, action.inCollections)
            is EditAction.RestoreImages -> restoreImages(action.ids)
        }
    }

    private suspend fun trashImages(ids: List<String>, inCollections: Int): Boolean {
        val failure = images.trash(ids)
        if (failure ==
            null
        ) {
            show(EditNotice.ImagesTrashed(ids, inCollections))
        } else {
            notDone(EditAction.TrashImages(ids, inCollections), failure)
        }
        return failure == null
    }

    private suspend fun restoreImages(ids: List<String>) {
        val failure = images.restore(ids)
        if (failure == null) show(EditNotice.ImagesRestored(ids)) else notDone(EditAction.RestoreImages(ids), failure)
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
                !isDone -> show(EditNotice.NotDone(action, EditFailure(ListFailure.Unavailable)))
                action is EditAction.TrashCollection -> {
                    // Asks once more, which tells every list.
                    collections.trashCollection(action.id)
                    show(EditNotice.CollectionTrashed(action.id, action.name))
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
        // They were sent together: one tells it for all.
        is EditAction.TrashImages -> images.isInTrash(action.ids.first())
        is EditAction.RestoreImages -> images.isInTrash(action.ids.first())?.not()
    }

    private suspend fun exists(collectionId: String): Boolean? = when (val result = lists.entry(collectionId)) {
        is CollectionEntryResult.Loaded -> true
        is CollectionEntryResult.Failed -> if (result.failure == ListFailure.Gone) false else null
    }

    private companion object {
        val LOOK_AGAIN = 5.seconds
    }
}
