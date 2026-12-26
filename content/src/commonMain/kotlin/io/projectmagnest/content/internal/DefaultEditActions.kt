package io.projectmagnest.content.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.CollectionEntry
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

    override fun onNoticeAction(number: Long) {
        val shown = mNotice.value?.takeIf { it.number == number } ?: return
        onNoticeSeen(number)
        scope.launch {
            when (val notice = shown.notice) {
                is EditNotice.CollectionTrashed -> restore(notice.id, notice.name)
                is EditNotice.NotDone -> when (val action = notice.action) {
                    is EditAction.TrashCollection -> trash(action.id, action.name)
                    is EditAction.RestoreCollection -> restore(action.id, action.name)
                }
                is EditNotice.CollectionRestored -> Unit
            }
        }
    }

    override fun onNoticeSeen(number: Long) = mNotice.update { if (it?.number == number) null else it }

    private fun show(notice: EditNotice) {
        numbers.update { it + 1 }
        mNotice.value = ShownNotice(numbers.value, notice)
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
            val id = when (action) {
                is EditAction.TrashCollection -> action.id
                is EditAction.RestoreCollection -> action.id
            }
            val found = when (val result = lists.entry(id)) {
                is CollectionEntryResult.Loaded -> result.entry as CollectionEntry.Collection
                is CollectionEntryResult.Failed -> if (result.failure == ListFailure.Gone) {
                    null
                } else {
                    delay(LOOK_AGAIN)
                    continue
                }
            }
            when (action) {
                is EditAction.TrashCollection -> if (found == null) {
                    // Asks once more, which tells every list.
                    collections.trashCollection(id)
                    show(EditNotice.CollectionTrashed(id, action.name))
                } else {
                    show(EditNotice.NotDone(action, EditFailure(ListFailure.Unavailable)))
                }
                is EditAction.RestoreCollection -> if (found == null) {
                    show(EditNotice.NotDone(action, EditFailure(ListFailure.Unavailable)))
                } else {
                    restore(id, action.name)
                }
            }
            return
        }
    }

    private companion object {
        val LOOK_AGAIN = 5.seconds
    }
}
