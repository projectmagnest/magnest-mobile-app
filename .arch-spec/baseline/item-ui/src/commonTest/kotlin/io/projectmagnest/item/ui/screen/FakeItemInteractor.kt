package io.projectmagnest.item.ui.screen

import kotlinx.coroutines.CompletableDeferred
import io.projectmagnest.item.domain.ItemInteractor
import io.projectmagnest.item.domain.ItemResult
import io.projectmagnest.item.domain.ItemSummary

/**
 * Hand-written fake of the domain interactor. Answers with [result] immediately, or — when [gate] is set —
 * suspends until the test completes the gate, so in-flight states are observable deterministically.
 */
class FakeItemInteractor(
    var result: ItemResult = ItemResult.Success(ItemSummary(itemCount = 3)),
) : ItemInteractor {

    var gate: CompletableDeferred<ItemResult>? = null
    var calls = 0
        private set

    override suspend fun loadSummary(): ItemResult {
        calls++
        return gate?.await() ?: result
    }
}
