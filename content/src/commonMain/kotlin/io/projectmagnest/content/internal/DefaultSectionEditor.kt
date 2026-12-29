package io.projectmagnest.content.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.DeleteSectionResult
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.MoveImagesResult
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.RestoreSectionResult
import io.projectmagnest.content.SaveSectionResult
import io.projectmagnest.content.Section
import io.projectmagnest.content.SectionEditor
import io.projectmagnest.content.SectionLists
import io.projectmagnest.content.SectionResult
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.content.di.ContentScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Changes sections on the server and tells [ContentChanges] once that is certain (PRJ-DATA-05, 06). */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultSectionEditor internal constructor(
    private val calls: SectionCalls,
    private val lists: SectionLists,
    private val changes: ContentChanges,
    @param:ContentScope private val scope: CoroutineScope,
) : SectionEditor {

    /** Collection and name of those whose creation got no answer: if the name is taken now, that was this phone. */
    private val unanswered = MutableStateFlow(emptySet<Pair<String, String>>())

    override suspend fun createSection(collectionId: String, name: String): SaveSectionResult = scope.finish {
        val wanted = name.trim()
        when (val answer = calls.create(collectionId, wanted)) {
            is EditAnswer.Done -> saved(answer.value)
            is EditAnswer.Refused -> {
                val refusal = refused(collectionId, null, answer)
                val mayBeOurs = refusal == SaveSectionResult.BadName(NameProblem.TAKEN) && (collectionId to wanted) in unanswered.value
                if (mayBeOurs) findCreated(collectionId, wanted) else refusal
            }
            EditAnswer.Lost -> {
                unanswered.update { it + (collectionId to wanted) }
                findCreated(collectionId, wanted)
            }
        }
    }

    /** The server refuses a second section of the same name, so an empty one written the same is the one that was created. */
    private suspend fun findCreated(collectionId: String, wanted: String): SaveSectionResult =
        when (val result = lists.sections(collectionId)) {
            is SectionsResult.Failed -> failed(collectionId, null, result.failure, isKnown = false)
            is SectionsResult.Loaded -> {
                val found = result.sections.find { it.name.equals(wanted, ignoreCase = true) }
                when {
                    found == null -> SaveSectionResult.Failed(EditFailure(ListFailure.Unavailable))
                    found.imageCount == 0L && found.name == wanted -> saved(found)
                    else -> SaveSectionResult.BadName(NameProblem.TAKEN)
                }
            }
        }

    override suspend fun renameSection(collectionId: String, id: String, base: String, name: String): SaveSectionResult = scope.finish {
        // The server knows no versions: whether somebody else was faster shows only right before.
        val before = when (val result = lists.section(collectionId, id)) {
            is SectionResult.Loaded -> result.section
            is SectionResult.Failed -> return@finish failed(collectionId, id, result.failure)
        }
        val wanted = name.trim()
        when {
            before.name == wanted -> saved(before)
            before.name != base -> SaveSectionResult.Conflict(before.name)
            else -> when (val answer = calls.rename(collectionId, id, wanted)) {
                is EditAnswer.Done -> saved(answer.value)
                is EditAnswer.Refused -> refused(collectionId, id, answer)
                EditAnswer.Lost -> checkSection(collectionId, id, wanted)
            }
        }
    }

    override suspend fun checkSection(collectionId: String, id: String?, name: String): SaveSectionResult {
        if (id == null) return findCreated(collectionId, name.trim())
        return when (val now = lists.section(collectionId, id)) {
            is SectionResult.Failed -> failed(collectionId, id, now.failure, isKnown = false)
            is SectionResult.Loaded ->
                if (now.section.name == name.trim()) saved(now.section) else SaveSectionResult.Failed(EditFailure(ListFailure.Unavailable))
        }
    }

    override suspend fun deleteSection(collectionId: String, id: String): DeleteSectionResult = scope.finish {
        when (val answer = calls.delete(collectionId, id)) {
            is EditAnswer.Done -> deleted(collectionId, id, answer.value)
            is EditAnswer.Refused -> {
                noticeGone(collectionId, id, answer.failure)
                DeleteSectionResult.Failed(EditFailure(answer.failure))
            }
            EditAnswer.Lost -> when (val now = lists.section(collectionId, id)) {
                is SectionResult.Loaded -> DeleteSectionResult.Failed(EditFailure(ListFailure.Unavailable))
                is SectionResult.Failed -> when (now.failure) {
                    ListFailure.SectionGone -> deleted(collectionId, id, imagesBack = null)
                    ListFailure.Gone -> {
                        noticeGone(collectionId, id, now.failure)
                        DeleteSectionResult.Failed(EditFailure(now.failure))
                    }
                    else -> DeleteSectionResult.Failed(EditFailure(now.failure, isKnown = false))
                }
            }
        }
    }

    private fun deleted(collectionId: String, id: String, imagesBack: Long?): DeleteSectionResult {
        changes.onSectionDeleted(collectionId, id)
        return DeleteSectionResult.Deleted(imagesBack)
    }

    override suspend fun restoreSection(collectionId: String, id: String): RestoreSectionResult = scope.finish {
        val answer = calls.restore(collectionId, id)
        if (answer is EditAnswer.Done) return@finish restored(answer.value)
        // Refused as never deleted: it may be back already.
        val now = lists.section(collectionId, id)
        if (now is SectionResult.Loaded) return@finish restored(now.section)
        val seen = (now as SectionResult.Failed).failure
        RestoreSectionResult.Failed(
            when {
                answer is EditAnswer.Refused -> EditFailure(answer.failure)
                seen == ListFailure.Gone -> EditFailure(ListFailure.Gone)
                // Not back, so it was not done.
                seen == ListFailure.SectionGone -> EditFailure(ListFailure.Unavailable)
                else -> EditFailure(seen, isKnown = false)
            },
        )
    }

    private fun restored(section: Section): RestoreSectionResult {
        changes.onSectionRestored(section.collectionId, section.id)
        return RestoreSectionResult.Restored(section)
    }

    override suspend fun moveToSections(
        collectionId: String,
        places: Map<String, String?>,
        from: String?,
        wasDone: Boolean,
    ): MoveImagesResult = scope.finish {
        val first = calls.place(collectionId, places)
        // Once more after a lost answer: moving an image to where it is changes nothing.
        when (val answer = if (first == EditAnswer.Lost) calls.place(collectionId, places) else first) {
            is EditAnswer.Done -> {
                val moved = answer.value.keys
                val isBeforeUnsure = wasDone || first == EditAnswer.Lost
                val before = if (isBeforeUnsure) {
                    answer.value.mapValues { (id, now) ->
                        if (now ==
                            places[id]
                        ) {
                            from
                        } else {
                            now
                        }
                    }
                } else {
                    answer.value
                }
                changes.onPlaced(collectionId, places.filterKeys { it in moved })
                val missing = places.keys - moved
                if (missing.isNotEmpty()) changes.onTakenOut(collectionId, missing)
                MoveImagesResult.Moved(before)
            }
            is EditAnswer.Refused -> {
                noticeGone(collectionId, places.values.distinct().singleOrNull(), answer.failure)
                MoveImagesResult.Failed(EditFailure(answer.failure))
            }
            EditAnswer.Lost -> MoveImagesResult.Failed(EditFailure(ListFailure.Unavailable, isKnown = false))
        }
    }

    private fun saved(section: Section): SaveSectionResult {
        unanswered.update { it - (section.collectionId to section.name) }
        changes.onChanged()
        return SaveSectionResult.Saved(section)
    }

    private fun failed(collectionId: String, id: String?, failure: ListFailure, isKnown: Boolean = true): SaveSectionResult {
        if (!noticeGone(collectionId, id, failure)) return SaveSectionResult.Failed(EditFailure(failure, isKnown))
        return SaveSectionResult.Gone
    }

    /** Returns whether the section or its collection is deleted. The images of a section are elsewhere then, so every list loads again. */
    private fun noticeGone(collectionId: String, id: String?, failure: ListFailure): Boolean {
        val gone = when (failure) {
            ListFailure.Gone -> collectionId
            ListFailure.SectionGone -> id
            else -> null
        } ?: return false
        changes.onGone(gone)
        changes.onChanged()
        return true
    }

    private fun refused(collectionId: String, id: String?, answer: EditAnswer.Refused): SaveSectionResult = when (answer.code) {
        "content.section-name-taken" -> SaveSectionResult.BadName(NameProblem.TAKEN)
        // The app never sends an empty name, so the server found it too long.
        "content.section-name-invalid" -> SaveSectionResult.BadName(NameProblem.TOO_LONG)
        else -> failed(collectionId, id, answer.failure)
    }
}
