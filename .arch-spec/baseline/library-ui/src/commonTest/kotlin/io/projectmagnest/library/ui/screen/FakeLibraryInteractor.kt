package io.projectmagnest.library.ui.screen

import kotlinx.coroutines.CompletableDeferred
import io.projectmagnest.library.domain.LibraryInteractor
import io.projectmagnest.library.domain.LibraryResult
import io.projectmagnest.library.domain.LibrarySummary

/**
 * Hand-written fake of the domain interactor. Answers with [result] immediately, or — when [gate] is set —
 * suspends until the test completes the gate, so in-flight states are observable deterministically.
 */
class FakeLibraryInteractor(
    var result: LibraryResult = LibraryResult.Success(LibrarySummary(itemCount = 3)),
) : LibraryInteractor {

    var gate: CompletableDeferred<LibraryResult>? = null
    var calls = 0
        private set

    override suspend fun loadSummary(): LibraryResult {
        calls++
        return gate?.await() ?: result
    }
}
