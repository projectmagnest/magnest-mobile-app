package io.projectmagnest.content.internal

import dev.zacsweers.metro.Inject
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.TrashLists

/**
 * Deletes for good and tells [ContentChanges] once that is certain (PRJ-DATA-05). Each returns `null` when it is done. A failure `Gone`
 * means that it is not in the trash any more, because it was restored or deleted elsewhere.
 */
@Inject
class TrashEditor internal constructor(
    private val calls: TrashCalls,
    private val lists: TrashLists,
    private val changes: ContentChanges,
) {
    suspend fun deleteImages(ids: List<String>): EditFailure? =
        // Once more after a lost answer: the server ignores what is deleted already.
        when (val answer = calls.deleteImages(ids).takeIf { it != EditAnswer.Lost } ?: calls.deleteImages(ids)) {
            is EditAnswer.Done -> null.also { changes.onErased(ids) }
            is EditAnswer.Refused -> EditFailure(answer.failure)
            EditAnswer.Lost -> Unknown
        }

    suspend fun deleteCollection(id: String): EditFailure? = when (val answer = calls.deleteCollection(id)) {
        is EditAnswer.Done -> null.also { changes.onErased(listOf(id)) }
        is EditAnswer.Refused -> EditFailure(answer.failure).also { if (answer.failure == ListFailure.Gone) changes.onChanged() }
        EditAnswer.Lost -> when (isCollectionInTrash(id)) {
            true -> EditFailure(ListFailure.Unavailable)
            false -> null.also { changes.onErased(listOf(id)) }
            null -> Unknown
        }
    }

    /**
     * Never sent twice: something that was moved to the trash meanwhile would be deleted without a question.
     *
     * @param known ids that are gone when it is done.
     */
    suspend fun empty(known: Set<String>): EditFailure? = when (val answer = calls.empty()) {
        is EditAnswer.Done -> null.also { changes.onErased(known) }
        is EditAnswer.Refused -> EditFailure(answer.failure)
        EditAnswer.Lost -> when (isEmpty()) {
            true -> null.also { changes.onErased(known) }
            false -> EditFailure(ListFailure.Unavailable).also { changes.onChanged() }
            null -> Unknown
        }
    }

    /** It was found out later that they are deleted. */
    fun onErased(ids: Collection<String>) = changes.onErased(ids)

    /** `null` when the server cannot be asked. */
    suspend fun isEmpty(): Boolean? = lists.summary()?.isEmpty

    /** `null` when the server cannot be asked. */
    suspend fun isCollectionInTrash(id: String): Boolean? {
        var cursor: String? = null
        do {
            val page = lists.collections(cursor, PAGE) as? ListPageResult.Loaded ?: return null
            if (page.items.any { it.id == id }) return true
            cursor = page.next
        } while (cursor != null)
        return false
    }

    private companion object {
        const val PAGE = 100
        val Unknown = EditFailure(ListFailure.Unavailable, isKnown = false)
    }
}
