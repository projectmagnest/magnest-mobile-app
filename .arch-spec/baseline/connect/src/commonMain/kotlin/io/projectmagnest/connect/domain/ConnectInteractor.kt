package io.projectmagnest.connect.domain

/** What the connect screen shows. Plain domain data: no platform or UI types. */
data class ConnectSummary(val itemCount: Int)

/**
 * Feature-level outcome of loading the summary. A sealed result, never an exception or an HTTP code: the
 * ViewModel branches on outcomes only, and every outcome is a case the compiler makes it handle.
 */
sealed interface ConnectResult {
    data class Success(val summary: ConnectSummary) : ConnectResult

    /** Could not load right now (offline, server trouble); retrying may help. */
    data object Unavailable : ConnectResult
}

/**
 * The only thing the connect ViewModels talk to. An interface so UI tests use a hand-written fake;
 * [DefaultConnectInteractor] is the production binding.
 */
interface ConnectInteractor {
    suspend fun loadSummary(): ConnectResult
}
