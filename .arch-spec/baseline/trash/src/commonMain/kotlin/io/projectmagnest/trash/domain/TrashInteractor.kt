package io.projectmagnest.trash.domain

/** What the trash screen shows. Plain domain data: no platform or UI types. */
data class TrashSummary(val itemCount: Int)

/**
 * Feature-level outcome of loading the summary. A sealed result, never an exception or an HTTP code: the
 * ViewModel branches on outcomes only, and every outcome is a case the compiler makes it handle.
 */
sealed interface TrashResult {
    data class Success(val summary: TrashSummary) : TrashResult

    /** Could not load right now (offline, server trouble); retrying may help. */
    data object Unavailable : TrashResult
}

/**
 * The only thing the trash ViewModels talk to. An interface so UI tests use a hand-written fake;
 * [DefaultTrashInteractor] is the production binding.
 */
interface TrashInteractor {
    suspend fun loadSummary(): TrashResult
}
