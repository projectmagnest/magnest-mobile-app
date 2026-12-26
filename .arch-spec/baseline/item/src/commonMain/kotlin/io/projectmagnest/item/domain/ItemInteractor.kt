package io.projectmagnest.item.domain

/** What the item screen shows. Plain domain data: no platform or UI types. */
data class ItemSummary(val itemCount: Int)

/**
 * Feature-level outcome of loading the summary. A sealed result, never an exception or an HTTP code: the
 * ViewModel branches on outcomes only, and every outcome is a case the compiler makes it handle.
 */
sealed interface ItemResult {
    data class Success(val summary: ItemSummary) : ItemResult

    /** Could not load right now (offline, server trouble); retrying may help. */
    data object Unavailable : ItemResult
}

/**
 * The only thing the item ViewModels talk to. An interface so UI tests use a hand-written fake;
 * [DefaultItemInteractor] is the production binding.
 */
interface ItemInteractor {
    suspend fun loadSummary(): ItemResult
}
