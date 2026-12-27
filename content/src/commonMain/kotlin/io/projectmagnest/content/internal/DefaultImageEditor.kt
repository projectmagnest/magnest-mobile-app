package io.projectmagnest.content.internal

import io.projectmagnest.content.EditActions
import io.projectmagnest.content.EditFailure
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageDetailsSource
import io.projectmagnest.content.ImageEditor
import io.projectmagnest.content.ImageTexts
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.SaveTextsResult
import io.projectmagnest.content.TextField
import io.projectmagnest.content.di.ContentScope
import io.projectmagnest.content.texts
import kotlinx.coroutines.CoroutineScope

/** Changes images on the server and tells [ContentChanges] once that is certain (PRJ-DATA-05). */
@Inject
@ContributesBinding(AppScope::class)
class DefaultImageEditor internal constructor(
    private val calls: EditCalls,
    private val images: ImageDetailsSource,
    private val changes: ContentChanges,
    @param:ContentScope private val scope: CoroutineScope,
) : ImageEditor {

    override suspend fun saveTexts(id: String, base: ImageTexts, mine: ImageTexts): SaveTextsResult = scope.finish {
        // The server knows no versions: whether somebody else was faster shows only right before.
        val before = when (val result = images.details(id, grid = null)) {
            is ImageDetailsResult.Loaded -> result.details
            is ImageDetailsResult.Failed -> return@finish failed(id, result.failure)
        }
        val theirs = before.texts
        val wanted = mine.trimmed()
        val conflicts = TextField.entries.filter { wanted[it] != base[it] && theirs[it] != base[it] && theirs[it] != wanted[it] }
        if (conflicts.isNotEmpty()) return@finish SaveTextsResult.Conflict(conflicts.toSet(), theirs)
        val merged = TextField.entries.fold(theirs) { texts, field ->
            if (wanted[field] != base[field]) texts.with(field, wanted[field]) else texts
        }
        if (merged == theirs) return@finish saved(id, base, before)
        when (val answer = calls.putTexts(id, merged)) {
            is EditAnswer.Done -> saved(id, base, answer.value)
            is EditAnswer.Refused -> failed(id, answer.failure)
            EditAnswer.Lost -> checkTexts(id, merged)
        }
    }

    override suspend fun checkTexts(id: String, mine: ImageTexts): SaveTextsResult = when (val now = images.details(id, grid = null)) {
        is ImageDetailsResult.Failed ->
            if (now.failure == ListFailure.Gone) failed(id, now.failure) else SaveTextsResult.Failed(now.failure, isKnown = false)
        is ImageDetailsResult.Loaded ->
            if (now.details.texts == mine.trimmed()) {
                saved(id, base = null, now.details)
            } else {
                SaveTextsResult.Failed(ListFailure.Unavailable)
            }
    }

    override suspend fun trash(ids: List<String>) = twice({ calls.trashImages(ids) }) { changes.onRemoved(ids) }

    override suspend fun restore(ids: List<String>) = twice({ calls.restoreImages(ids) }) { changes.onRestored(ids) }

    override suspend fun keepOriginal(id: String) = twice({ calls.keepOriginal(id) }) { }

    override suspend fun countInCollections(ids: List<String>): Int? {
        val only =
            ids.singleOrNull() ?: return ids.chunked(EditActions.IMAGES_AT_ONCE).sumOf { calls.countInCollections(it) ?: return null }
        return (images.details(only, grid = null) as? ImageDetailsResult.Loaded)?.details?.collections?.size
    }

    override suspend fun isInTrash(id: String): Boolean? = calls.isInTrash(id)

    /** Once more after a lost answer: the server ignores what is done already. */
    private suspend fun twice(call: suspend () -> EditAnswer<Unit>, onDone: () -> Unit): EditFailure? = scope.finish {
        when (val answer = call().takeIf { it != EditAnswer.Lost } ?: call()) {
            is EditAnswer.Done -> null.also { onDone() }
            is EditAnswer.Refused -> EditFailure(answer.failure)
            EditAnswer.Lost -> EditFailure(ListFailure.Unavailable, isKnown = false)
        }
    }

    private fun saved(id: String, base: ImageTexts?, details: ImageDetails): SaveTextsResult {
        if (base?.title != details.texts.title) changes.onRetitled(id, details.image.title)
        return SaveTextsResult.Saved(details)
    }

    private suspend fun failed(id: String, failure: ListFailure): SaveTextsResult = when {
        failure != ListFailure.Gone -> SaveTextsResult.Failed(failure)
        else -> when (calls.isInTrash(id)) {
            true -> SaveTextsResult.InTrash
            false -> SaveTextsResult.Gone
            null -> SaveTextsResult.Failed(ListFailure.Unavailable)
        }
    }
}
