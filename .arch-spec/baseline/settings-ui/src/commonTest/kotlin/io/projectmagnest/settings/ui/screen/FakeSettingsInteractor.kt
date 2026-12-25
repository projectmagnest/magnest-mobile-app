package io.projectmagnest.settings.ui.screen

import kotlinx.coroutines.CompletableDeferred
import io.projectmagnest.settings.domain.SettingsInteractor
import io.projectmagnest.settings.domain.SettingsResult
import io.projectmagnest.settings.domain.SettingsSummary

/**
 * Hand-written fake of the domain interactor. Answers with [result] immediately, or — when [gate] is set —
 * suspends until the test completes the gate, so in-flight states are observable deterministically.
 */
class FakeSettingsInteractor(
    var result: SettingsResult = SettingsResult.Success(SettingsSummary(itemCount = 3)),
) : SettingsInteractor {

    var gate: CompletableDeferred<SettingsResult>? = null
    var calls = 0
        private set

    override suspend fun loadSummary(): SettingsResult {
        calls++
        return gate?.await() ?: result
    }
}
