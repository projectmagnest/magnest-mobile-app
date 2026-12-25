package io.projectmagnest.coretesting

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * `runTest` with `Dispatchers.Main` replaced by [dispatcher] for the duration of the test, so code using
 * `viewModelScope` runs on it (a host test has no main thread loop). Create the ViewModel **inside** the block.
 *
 * ```
 * @Test fun `x`() = runMainTest { val vm = vm(); vm.onRetry(); assertEquals(…, vm.uiState.value) }
 * ```
 *
 * The default [UnconfinedTestDispatcher] runs launched coroutines eagerly, which suits ViewModel tests that
 * assert `uiState.value` right after an intent. Pass a `StandardTestDispatcher` to control ordering by hand; `Main` and
 * the test body share its scheduler either way.
 *
 * A function and not a JUnit rule: shared tests also run on iOS, where there is no JUnit.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun runMainTest(
    dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
    block: suspend TestScope.() -> Unit,
): TestResult {
    Dispatchers.setMain(dispatcher)
    try {
        return runTest(dispatcher, testBody = block)
    } finally {
        Dispatchers.resetMain()
    }
}
