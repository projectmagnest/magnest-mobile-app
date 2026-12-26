package io.projectmagnest.trash.ui.screen

import kotlinx.coroutines.CompletableDeferred
import io.projectmagnest.trash.domain.TrashInteractor
import io.projectmagnest.trash.domain.TrashResult
import io.projectmagnest.trash.domain.TrashSummary

/**
 * Hand-written fake of the domain interactor. Answers with [result] immediately, or — when [gate] is set —
 * suspends until the test completes the gate, so in-flight states are observable deterministically.
 */
class FakeTrashInteractor(
    var result: TrashResult = TrashResult.Success(TrashSummary(itemCount = 3)),
) : TrashInteractor {

    var gate: CompletableDeferred<TrashResult>? = null
    var calls = 0
        private set

    override suspend fun loadSummary(): TrashResult {
        calls++
        return gate?.await() ?: result
    }
}
