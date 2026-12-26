package io.projectmagnest.collections.domain

/** What the collections screen shows. Plain domain data: no platform or UI types. */
data class CollectionsSummary(val itemCount: Int)

/**
 * Feature-level outcome of loading the summary. A sealed result, never an exception or an HTTP code: the
 * ViewModel branches on outcomes only, and every outcome is a case the compiler makes it handle.
 */
sealed interface CollectionsResult {
    data class Success(val summary: CollectionsSummary) : CollectionsResult

    /** Could not load right now (offline, server trouble); retrying may help. */
    data object Unavailable : CollectionsResult
}

/**
 * The only thing the collections ViewModels talk to. An interface so UI tests use a hand-written fake;
 * [DefaultCollectionsInteractor] is the production binding.
 */
interface CollectionsInteractor {
    suspend fun loadSummary(): CollectionsResult
}
