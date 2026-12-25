package io.projectmagnest.home.domain

/** What the home screen shows. Plain domain data: no platform or UI types. */
data class HomeSummary(val itemCount: Int)

/**
 * Feature-level outcome of loading the summary. A sealed result, never an exception or an HTTP code: the
 * ViewModel branches on outcomes only, and every outcome is a case the compiler makes it handle.
 */
sealed interface HomeResult {
    data class Success(val summary: HomeSummary) : HomeResult

    /** Could not load right now (offline, server trouble); retrying may help. */
    data object Unavailable : HomeResult
}

/**
 * The only thing the home ViewModels talk to. An interface so UI tests use a hand-written fake;
 * [DefaultHomeInteractor] is the production binding.
 */
interface HomeInteractor {
    suspend fun loadSummary(): HomeResult

    /** Ends the access on the server too. */
    suspend fun signOut()
}
