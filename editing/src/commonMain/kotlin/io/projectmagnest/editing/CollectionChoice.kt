package io.projectmagnest.editing

import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.content.SaveSectionResult

/**
 * One line in the list of collections or sections to choose from.
 *
 * @param id `null` for Unsorted or "No section", which have no [name] of their own.
 * @param isBusy the choice is being saved.
 * @param isNow it is so already.
 * @param isHidden a collection that is hidden from the library.
 */
data class CollectionRow(
    val id: String?,
    val name: String?,
    val isSelected: Boolean,
    val isBusy: Boolean = false,
    val isNow: Boolean = false,
    val isHidden: Boolean = false,
)

/** The field for a new collection. */
data class NewCollectionField(val name: String, val problem: NewCollectionProblem? = null, val isCreating: Boolean = false)

sealed interface NewCollectionProblem {
    data class Name(val problem: NameProblem) : NewCollectionProblem

    /** The server did not create it. */
    data object NoAnswer : NewCollectionProblem

    /** The answer was lost. Trying again finds the collection if it was created. */
    data object Unknown : NewCollectionProblem
    data object NotAllowed : NewCollectionProblem
}

/** `null` when the section was created. */
fun SaveSectionResult.toNewCollectionProblem(): NewCollectionProblem? = when (this) {
    is SaveSectionResult.Saved -> null
    is SaveSectionResult.BadName -> NewCollectionProblem.Name(problem)
    is SaveSectionResult.Failed -> reason.toNewCollectionProblem()
    is SaveSectionResult.Conflict, SaveSectionResult.Gone -> NewCollectionProblem.NoAnswer
}

private fun EditFailure.toNewCollectionProblem() = when {
    !isKnown -> NewCollectionProblem.Unknown
    failure == ListFailure.NotAllowed -> NewCollectionProblem.NotAllowed
    else -> NewCollectionProblem.NoAnswer
}

/** `null` when the collection was created. */
fun SaveCollectionResult.toNewCollectionProblem(): NewCollectionProblem? = when (this) {
    is SaveCollectionResult.Saved -> null
    is SaveCollectionResult.BadName -> NewCollectionProblem.Name(problem)
    is SaveCollectionResult.Failed -> reason.toNewCollectionProblem()
    is SaveCollectionResult.Conflict, SaveCollectionResult.Gone -> NewCollectionProblem.NoAnswer
}

/**
 * @param search `null`: there are few enough to see them all.
 * @param newCollection `null`: the user has not asked for one.
 * @param canCreate a new one needs the server.
 */
data class CollectionPicker(
    val rows: List<CollectionRow> = listOf(CollectionRow(null, null, isSelected = true)),
    val search: String? = null,
    val newCollection: NewCollectionField? = null,
    val canCreate: Boolean = true,
) {
    companion object {
        /** Above this many the list gets a search field (EXT-IMG-2). */
        const val SEARCH_ABOVE = 10
    }
}
