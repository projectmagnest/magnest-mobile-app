package io.projectmagnest.saving.ui.screen

import kotlinx.coroutines.CompletableDeferred
import io.projectmagnest.saving.domain.SavingInteractor
import io.projectmagnest.saving.domain.SavingResult
import io.projectmagnest.saving.domain.SavingSummary

/**
 * Hand-written fake of the domain interactor. Answers with [result] immediately, or — when [gate] is set —
 * suspends until the test completes the gate, so in-flight states are observable deterministically.
 */
class FakeSavingInteractor(
    var result: SavingResult = SavingResult.Success(SavingSummary(itemCount = 3)),
) : SavingInteractor {

    var gate: CompletableDeferred<SavingResult>? = null
    var calls = 0
        private set

    override suspend fun loadSummary(): SavingResult {
        calls++
        return gate?.await() ?: result
    }
}
