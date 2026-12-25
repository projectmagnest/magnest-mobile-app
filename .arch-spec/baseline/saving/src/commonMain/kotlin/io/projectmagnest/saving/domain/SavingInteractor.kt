package io.projectmagnest.saving.domain

/** What the saving screen shows. Plain domain data: no platform or UI types. */
data class SavingSummary(val itemCount: Int)

/**
 * Feature-level outcome of loading the summary. A sealed result, never an exception or an HTTP code: the
 * ViewModel branches on outcomes only, and every outcome is a case the compiler makes it handle.
 */
sealed interface SavingResult {
    data class Success(val summary: SavingSummary) : SavingResult

    /** Could not load right now (offline, server trouble); retrying may help. */
    data object Unavailable : SavingResult
}

/**
 * The only thing the saving ViewModels talk to. An interface so UI tests use a hand-written fake;
 * [DefaultSavingInteractor] is the production binding.
 */
interface SavingInteractor {
    suspend fun loadSummary(): SavingResult
}
