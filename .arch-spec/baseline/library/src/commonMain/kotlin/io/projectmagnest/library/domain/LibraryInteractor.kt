package io.projectmagnest.library.domain

/** What the library screen shows. Plain domain data: no platform or UI types. */
data class LibrarySummary(val itemCount: Int)

/**
 * Feature-level outcome of loading the summary. A sealed result, never an exception or an HTTP code: the
 * ViewModel branches on outcomes only, and every outcome is a case the compiler makes it handle.
 */
sealed interface LibraryResult {
    data class Success(val summary: LibrarySummary) : LibraryResult

    /** Could not load right now (offline, server trouble); retrying may help. */
    data object Unavailable : LibraryResult
}

/**
 * The only thing the library ViewModels talk to. An interface so UI tests use a hand-written fake;
 * [DefaultLibraryInteractor] is the production binding.
 */
interface LibraryInteractor {
    suspend fun loadSummary(): LibraryResult
}
