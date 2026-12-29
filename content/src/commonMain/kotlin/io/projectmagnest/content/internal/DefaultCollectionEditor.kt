package io.projectmagnest.content.internal

import io.projectmagnest.content.TrashCheckResult
import io.projectmagnest.content.SetHiddenResult
import io.projectmagnest.content.LibraryDoubt
import io.projectmagnest.content.PlaceInCollection
import io.projectmagnest.content.AddImagesResult
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.CollectionField
import io.projectmagnest.content.CollectionLists
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.RemoveImagesResult
import io.projectmagnest.content.RestoreCollectionResult
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.content.di.ContentScope
import io.projectmagnest.content.texts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Changes collections on the server and tells [ContentChanges] once that is certain (PRJ-DATA-05, 06). */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultCollectionEditor internal constructor(
    private val calls: CollectionCalls,
    private val lists: CollectionLists,
    private val changes: ContentChanges,
    private val doubt: LibraryDoubt,
    @param:ContentScope private val scope: CoroutineScope,
) : CollectionEditor {

    /** Names whose creation got no answer: if one is taken now, that was this phone. */
    private val unanswered = MutableStateFlow(emptySet<String>())

    override suspend fun collectionNames(): List<NamedCollection>? = calls.names()

    override suspend fun createCollection(texts: CollectionTexts): SaveCollectionResult = scope.finish {
        val wanted = texts.trimmed()
        when (val answer = calls.create(wanted)) {
            is EditAnswer.Done -> saved(answer.value)
            is EditAnswer.Refused -> {
                val refusal = refused(answer)
                val mayBeOurs = refusal == SaveCollectionResult.BadName(NameProblem.TAKEN) && wanted.name in unanswered.value
                if (mayBeOurs) findCreated(wanted) else refusal
            }
            EditAnswer.Lost -> {
                unanswered.update { it + wanted.name }
                findCreated(wanted)
            }
        }
    }

    /** The server refuses a second collection of the same name, so one that is empty and described the same is the one that was created. */
    private suspend fun findCreated(wanted: CollectionTexts): SaveCollectionResult {
        val names = calls.names() ?: return SaveCollectionResult.Failed(EditFailure(ListFailure.Unavailable, isKnown = false))
        val found = names.find { it.name.equals(wanted.name, ignoreCase = true) }
            ?: return SaveCollectionResult.Failed(EditFailure(ListFailure.Unavailable))
        val collection = when (val entry = lists.entry(found.id)) {
            is CollectionEntryResult.Loaded -> entry.entry as CollectionEntry.Collection
            is CollectionEntryResult.Failed -> return SaveCollectionResult.Failed(EditFailure(entry.failure, isKnown = false))
        }
        val isOurs = collection.imageCount == 0L && collection.texts == wanted
        return if (isOurs) saved(collection) else SaveCollectionResult.BadName(NameProblem.TAKEN)
    }

    override suspend fun saveCollection(id: String, base: CollectionTexts, mine: CollectionTexts): SaveCollectionResult = scope.finish {
        // The server knows no versions: whether somebody else was faster shows only right before.
        val before = when (val result = lists.entry(id)) {
            is CollectionEntryResult.Loaded -> result.entry as CollectionEntry.Collection
            is CollectionEntryResult.Failed -> return@finish failed(id, EditFailure(result.failure))
        }
        val theirs = before.texts
        val wanted = mine.trimmed()
        val changed = CollectionField.entries.filter { wanted[it] != base[it] }
        val conflicts = changed.filter { theirs[it] != base[it] && theirs[it] != wanted[it] }
        if (conflicts.isNotEmpty()) return@finish SaveCollectionResult.Conflict(conflicts.toSet(), theirs)
        val merged = changed.fold(theirs) { texts, field -> texts.with(field, wanted[field]) }
        if (merged == theirs) return@finish saved(before)
        when (val answer = calls.update(id, merged)) {
            is EditAnswer.Done -> saved(answer.value)
            is EditAnswer.Refused -> if (answer.failure == ListFailure.Gone) failed(id, EditFailure(ListFailure.Gone)) else refused(answer)
            EditAnswer.Lost -> checkCollection(id, merged)
        }
    }

    override suspend fun checkCollection(id: String?, mine: CollectionTexts): SaveCollectionResult {
        if (id == null) return findCreated(mine.trimmed())
        return when (val now = lists.entry(id)) {
            is CollectionEntryResult.Failed -> failed(id, EditFailure(now.failure, isKnown = now.failure == ListFailure.Gone))
            is CollectionEntryResult.Loaded -> {
                val collection = now.entry as CollectionEntry.Collection
                val isSaved = collection.texts == mine.trimmed()
                if (isSaved) saved(collection) else SaveCollectionResult.Failed(EditFailure(ListFailure.Unavailable))
            }
        }
    }

    override suspend fun checkTrash(id: String): TrashCheckResult = when (val answer = calls.checkTrash(id)) {
        is EditAnswer.Done -> TrashCheckResult.Loaded(answer.value)
        is EditAnswer.Refused -> TrashCheckResult.Failed(answer.failure).also { if (answer.failure == ListFailure.Gone) changes.onGone(id) }
        EditAnswer.Lost -> TrashCheckResult.Failed(ListFailure.Unavailable)
    }

    override suspend fun trashCollection(id: String, withImages: Boolean): EditFailure? = mayHide({ it?.isKnown == true }) {
        val failure = sendToTrash(id, withImages)
        // Which images went with it, only the server knows. None of them may stay readable on the phone.
        val isInTrash = failure == null || failure.failure == ListFailure.Gone
        if (withImages && isInTrash) changes.onFilesOutdated(ids = null)
        failure
    }

    private suspend fun sendToTrash(id: String, withImages: Boolean): EditFailure? =
        when (val answer = calls.trash(id, withImages)) {
            is EditAnswer.Done -> null.also { changes.onRemoved(listOf(id)) }
            is EditAnswer.Refused -> EditFailure(answer.failure).also { if (answer.failure == ListFailure.Gone) changes.onGone(id) }
            EditAnswer.Lost -> when (val now = lists.entry(id)) {
                is CollectionEntryResult.Loaded -> EditFailure(ListFailure.Unavailable)
                is CollectionEntryResult.Failed ->
                    if (now.failure == ListFailure.Gone) {
                        null.also { changes.onRemoved(listOf(id)) }
                    } else {
                        EditFailure(now.failure, isKnown = false)
                    }
            }
        }

    // It may have been a hidden one: that shows only afterwards.
    override suspend fun restoreCollection(id: String): RestoreCollectionResult = mayHide(
        { it is RestoreCollectionResult.Failed && it.reason.isKnown },
        isCertain = true,
    ) {
        val answer = calls.restore(id)
        if (answer is EditAnswer.Done) return@mayHide restored(answer.value)
        // Refused as not in the trash: it may be back already.
        val now = lists.entry(id)
        if (now is CollectionEntryResult.Loaded) return@mayHide restored(now.entry as CollectionEntry.Collection)
        val seen = (now as CollectionEntryResult.Failed).failure
        RestoreCollectionResult.Failed(
            when {
                answer is EditAnswer.Refused -> EditFailure(answer.failure)
                // Not back, so it was not done.
                seen == ListFailure.Gone -> EditFailure(ListFailure.Unavailable)
                else -> EditFailure(seen, isKnown = false)
            },
        )
    }

    override suspend fun addToCollection(id: String, images: Map<String, PlaceInCollection?>): EditFailure? = mayHide({
        it?.isKnown == true
    }) {
        // Once more after a lost answer: the server ignores what is in the collection already.
        when (val answer = calls.add(id, images).takeIf { it != EditAnswer.Lost } ?: calls.add(id, images)) {
            is EditAnswer.Done -> null.also { changes.onAdded(id, images.keys) }
            is EditAnswer.Refused -> EditFailure(answer.failure)
            EditAnswer.Lost -> EditFailure(ListFailure.Unavailable, isKnown = false)
        }
    }

    override suspend fun addImages(id: String, images: Map<String, PlaceInCollection?>): AddImagesResult = mayHide({ false }) {
        val missing = mutableSetOf<String>()
        val added = mutableListOf<String>()
        val reason = addInParts(id, images.toList(), added, missing)
        if (added.isNotEmpty()) changes.onAdded(id, added)
        missing.forEach(changes::onGone)
        if (reason?.failure == ListFailure.Gone) changes.onGone(id)
        if (reason == null) AddImagesResult.Added(missing) else AddImagesResult.Failed(reason)
    }

    /** The server refuses all of them because of one that is deleted, and does not say which: halves find it. */
    private suspend fun addInParts(
        id: String,
        images: List<Pair<String, PlaceInCollection?>>,
        added: MutableList<String>,
        missing: MutableSet<String>,
    ): EditFailure? {
        val request = images.toMap()
        return when (val answer = calls.add(id, request).takeIf { it != EditAnswer.Lost } ?: calls.add(id, request)) {
            is EditAnswer.Done -> null.also { added += request.keys }
            is EditAnswer.Refused -> when {
                answer.code != ITEM_NOT_FOUND -> EditFailure(answer.failure)
                images.size == 1 -> null.also { missing += request.keys }
                else -> images.chunked((images.size + 1) / 2).firstNotNullOfOrNull { addInParts(id, it, added, missing) }
            }
            EditAnswer.Lost -> EditFailure(ListFailure.Unavailable, isKnown = false)
        }
    }

    override suspend fun removeFromCollection(id: String, images: List<String>): RemoveImagesResult = mayHide(
        { it is RemoveImagesResult.Failed && it.reason.isKnown },
    ) {
        val first = calls.remove(id, images)
        when (val answer = if (first == EditAnswer.Lost) calls.remove(id, images) else first) {
            is EditAnswer.Done -> {
                changes.onTakenOut(id, images)
                // The second answer does not know what the first request took out.
                val unknown = if (first == EditAnswer.Lost) images.associateWith { null } else emptyMap()
                RemoveImagesResult.Removed(unknown + answer.value)
            }
            is EditAnswer.Refused -> RemoveImagesResult.Failed(EditFailure(answer.failure))
            EditAnswer.Lost -> RemoveImagesResult.Failed(EditFailure(ListFailure.Unavailable, isKnown = false))
        }
    }

    override suspend fun setHidden(id: String, isHidden: Boolean): SetHiddenResult =
        if (isHidden) {
            mayHide({ it is SetHiddenResult.Failed && it.reason.isKnown }, isCertain = true) { sendHidden(id, isHidden = true) }
        } else {
            // What is kept lacks images then, but shows none it must not.
            scope.finish { sendHidden(id, isHidden = false).also { if (it is SetHiddenResult.Done) changes.onLibraryChanged() } }
        }

    private suspend fun sendHidden(id: String, isHidden: Boolean): SetHiddenResult = when (val answer = calls.setHidden(id, isHidden)) {
        is EditAnswer.Done -> hidden(isHidden, answer.value)
        is EditAnswer.Refused -> notHidden(id, EditFailure(answer.failure))
        EditAnswer.Lost -> when (val now = lists.entry(id)) {
            is CollectionEntryResult.Loaded ->
                if ((now.entry as CollectionEntry.Collection).isHidden == isHidden) {
                    hidden(isHidden, images = null)
                } else {
                    SetHiddenResult.Failed(EditFailure(ListFailure.Unavailable))
                }
            is CollectionEntryResult.Failed -> notHidden(id, EditFailure(now.failure, isKnown = now.failure == ListFailure.Gone))
        }
    }

    private suspend fun hidden(isHidden: Boolean, images: Long?): SetHiddenResult {
        doubt.onListed(hasHidden = isHidden)
        changes.onChanged()
        return SetHiddenResult.Done(images)
    }

    private fun notHidden(id: String, reason: EditFailure): SetHiddenResult {
        if (reason.failure == ListFailure.Gone) changes.onGone(id)
        return SetHiddenResult.Failed(reason)
    }

    /** Which images the library shows depends on all collections of an image, so most changes can hide some (see [LibraryDoubt]). */
    private suspend fun <T> mayHide(isUndone: (T) -> Boolean, isCertain: Boolean = false, change: suspend () -> T): T =
        scope.finish { doubt.during(isCertain, isUndone, change) }

    private fun saved(collection: CollectionEntry.Collection): SaveCollectionResult {
        unanswered.update { it - collection.name }
        changes.onChanged()
        return SaveCollectionResult.Saved(collection)
    }

    private fun restored(collection: CollectionEntry.Collection): RestoreCollectionResult {
        changes.onRestored(listOf(collection.id))
        return RestoreCollectionResult.Restored(collection)
    }

    private fun failed(id: String, reason: EditFailure): SaveCollectionResult = if (reason.failure == ListFailure.Gone) {
        changes.onGone(id)
        SaveCollectionResult.Gone
    } else {
        SaveCollectionResult.Failed(reason)
    }

    private fun refused(answer: EditAnswer.Refused): SaveCollectionResult = when (answer.code) {
        "content.collection-name-taken" -> SaveCollectionResult.BadName(NameProblem.TAKEN)
        "content.collection-name-reserved" -> SaveCollectionResult.BadName(NameProblem.RESERVED)
        // The app never sends an empty name, so the server found it too long.
        "content.collection-name-invalid" -> SaveCollectionResult.BadName(NameProblem.TOO_LONG)
        else -> SaveCollectionResult.Failed(EditFailure(answer.failure))
    }
}

/** Brings a change to its end, also when the screen that asked for it is closed: half of it would be neither done nor told. */
internal suspend fun <T> CoroutineScope.finish(change: suspend () -> T): T = async { change() }.await()
