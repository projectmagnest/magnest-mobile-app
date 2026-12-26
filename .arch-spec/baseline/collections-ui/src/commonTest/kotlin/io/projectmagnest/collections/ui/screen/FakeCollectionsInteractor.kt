package io.projectmagnest.collections.ui.screen

import kotlinx.coroutines.CompletableDeferred
import io.projectmagnest.collections.domain.CollectionsInteractor
import io.projectmagnest.collections.domain.CollectionsResult
import io.projectmagnest.collections.domain.CollectionsSummary

/**
 * Hand-written fake of the domain interactor. Answers with [result] immediately, or — when [gate] is set —
 * suspends until the test completes the gate, so in-flight states are observable deterministically.
 */
class FakeCollectionsInteractor(
    var result: CollectionsResult = CollectionsResult.Success(CollectionsSummary(itemCount = 3)),
) : CollectionsInteractor {

    var gate: CompletableDeferred<CollectionsResult>? = null
    var calls = 0
        private set

    override suspend fun loadSummary(): CollectionsResult {
        calls++
        return gate?.await() ?: result
    }
}
