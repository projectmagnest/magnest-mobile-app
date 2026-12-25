package io.projectmagnest.settings.domain

/** What the settings screen shows. Plain domain data: no platform or UI types. */
data class SettingsSummary(val itemCount: Int)

/**
 * Feature-level outcome of loading the summary. A sealed result, never an exception or an HTTP code: the
 * ViewModel branches on outcomes only, and every outcome is a case the compiler makes it handle.
 */
sealed interface SettingsResult {
    data class Success(val summary: SettingsSummary) : SettingsResult

    /** Could not load right now (offline, server trouble); retrying may help. */
    data object Unavailable : SettingsResult
}

/**
 * The only thing the settings ViewModels talk to. An interface so UI tests use a hand-written fake;
 * [DefaultSettingsInteractor] is the production binding.
 */
interface SettingsInteractor {
    suspend fun loadSummary(): SettingsResult
}
