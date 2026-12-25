package io.projectmagnest.connect.ui.screen

import kotlinx.coroutines.CompletableDeferred
import io.projectmagnest.connect.domain.ConnectInteractor
import io.projectmagnest.connect.domain.ConnectResult
import io.projectmagnest.connect.domain.ConnectSummary

/**
 * Hand-written fake of the domain interactor. Answers with [result] immediately, or — when [gate] is set —
 * suspends until the test completes the gate, so in-flight states are observable deterministically.
 */
class FakeConnectInteractor(
    var result: ConnectResult = ConnectResult.Success(ConnectSummary(itemCount = 3)),
) : ConnectInteractor {

    var gate: CompletableDeferred<ConnectResult>? = null
    var calls = 0
        private set

    override suspend fun loadSummary(): ConnectResult {
        calls++
        return gate?.await() ?: result
    }
}
