package io.projectmagnest.home.ui.screen

import kotlinx.coroutines.CompletableDeferred
import io.projectmagnest.home.domain.HomeInteractor
import io.projectmagnest.home.domain.HomeResult
import io.projectmagnest.home.domain.HomeSummary

/**
 * Hand-written fake of the domain interactor. Answers with [result] immediately, or — when [gate] is set —
 * suspends until the test completes the gate, so in-flight states are observable deterministically.
 */
class FakeHomeInteractor(
    var result: HomeResult = HomeResult.Success(HomeSummary(itemCount = 3)),
) : HomeInteractor {

    var gate: CompletableDeferred<HomeResult>? = null
    var calls = 0
        private set
    var signOuts = 0
        private set

    override suspend fun loadSummary(): HomeResult {
        calls++
        return gate?.await() ?: result
    }

    override suspend fun signOut() {
        signOuts++
    }
}
