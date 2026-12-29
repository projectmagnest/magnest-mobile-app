package io.projectmagnest.content

sealed interface SaveSectionResult {
    data class Saved(val section: Section) : SaveSectionResult
    data class BadName(val problem: NameProblem) : SaveSectionResult

    /** It was renamed elsewhere since the user started. Nothing was saved. @param theirs its name now. */
    data class Conflict(val theirs: String) : SaveSectionResult

    /** The section, or its whole collection. */
    data object Gone : SaveSectionResult
    data class Failed(val reason: EditFailure) : SaveSectionResult
}

sealed interface DeleteSectionResult {
    /** @param imagesBack how many images are in no section now; `null` when the answer was lost. */
    data class Deleted(val imagesBack: Long?) : DeleteSectionResult
    data class Failed(val reason: EditFailure) : DeleteSectionResult
}

sealed interface RestoreSectionResult {
    /** @param section with a number behind its name if that was taken meanwhile. */
    data class Restored(val section: Section) : RestoreSectionResult

    /** [ListFailure.SectionGone]: more than an hour has passed. */
    data class Failed(val reason: EditFailure) : RestoreSectionResult
}

sealed interface MoveImagesResult {
    /** @param before the section each image was in, `null` for none; for "Undo". An image that is not in the collection is missing. */
    data class Moved(val before: Map<String, String?>) : MoveImagesResult

    /** [ListFailure.SectionGone]: one of the sections to move to. Nothing was moved. */
    data class Failed(val reason: EditFailure) : MoveImagesResult
}

/**
 * Changes the sections of a collection (CORE-SEC-4, 7, 8). Every screen learns of it through [ContentChanges]. What was begun is brought to
 * its end, also when the caller is gone.
 */
interface SectionEditor {
    suspend fun createSection(collectionId: String, name: String): SaveSectionResult

    /** @param base the name the user started from, as the server gave it. */
    suspend fun renameSection(collectionId: String, id: String, base: String, name: String): SaveSectionResult

    /** After an unknown outcome: what the server has now. Changes nothing. @param id `null` for one that was to be created. */
    suspend fun checkSection(collectionId: String, id: String?, name: String): SaveSectionResult

    /** Its images stay in the collection, in no section. */
    suspend fun deleteSection(collectionId: String, id: String): DeleteSectionResult
    suspend fun restoreSection(collectionId: String, id: String): RestoreSectionResult

    /**
     * Within the collection (CORE-SEC-5, 6).
     *
     * @param places the section for each image, `null` for none.
     * @param from where the images are as far as the app knows. It counts only when an answer was lost: the next one names the new place.
     * @param wasDone an earlier request moved them already.
     */
    suspend fun moveToSections(
        collectionId: String,
        places: Map<String, String?>,
        from: String?,
        wasDone: Boolean = false,
    ): MoveImagesResult
}

/** The server's rules for the name of a section (CORE-SEC-4), as far as the phone can check them. */
fun sectionNameProblemOf(name: String): NameProblem? = nameProblemOf(name).takeIf { it != NameProblem.RESERVED }
