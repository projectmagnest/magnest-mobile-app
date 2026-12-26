package io.projectmagnest.collections.ui.screen

import kotlinx.coroutines.CompletableDeferred
import kotlin.test.assertEquals
import kotlin.test.Test
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.collections.domain.CollectionsResult
import io.projectmagnest.collections.domain.CollectionsSummary

class CollectionsViewModelTest {

    private val interactor = FakeCollectionsInteractor()

    private class RecordingCallbacks : CollectionsViewModelContract.UiCallbacks {
        var backs = 0
        override fun goBack() {
            backs++
        }
    }

    private fun vm() = CollectionsViewModel(interactor)

    // region loading

    @Test
    fun `shows loading until the first load answers`() = runMainTest {
        interactor.gate = CompletableDeferred()
        val vm = vm()

        assertEquals(CollectionsUxState.Loading, vm.uiState.value)

        interactor.gate!!.complete(CollectionsResult.Success(CollectionsSummary(itemCount = 2)))
        assertEquals(CollectionsUxState.Content(itemCount = 2), vm.uiState.value)
    }

    @Test
    fun `a first load that fails shows the failure body and retry recovers`() = runMainTest {
        interactor.result = CollectionsResult.Unavailable
        val vm = vm()
        assertEquals(CollectionsUxState.Failure, vm.uiState.value)

        interactor.result = CollectionsResult.Success(CollectionsSummary(itemCount = 1))
        vm.onRetry()

        assertEquals(CollectionsUxState.Content(itemCount = 1), vm.uiState.value)
        assertEquals(2, interactor.calls)
    }

    // endregion

    // region refresh

    @Test
    fun `a failed refresh keeps the content and raises a dismissible notice`() = runMainTest {
        val vm = vm()
        interactor.result = CollectionsResult.Unavailable

        vm.onRefresh()

        assertEquals(
            CollectionsUxState.Content(itemCount = 3, notice = CollectionsNotice.RefreshFailed),
            vm.uiState.value,
        )

        vm.onNoticeDismissed()
        assertEquals(CollectionsUxState.Content(itemCount = 3), vm.uiState.value)
    }

    @Test
    fun `a refresh in flight shows the spinner and ignores a second refresh`() = runMainTest {
        val vm = vm()
        interactor.gate = CompletableDeferred()

        vm.onRefresh()
        vm.onRefresh()

        assertEquals(CollectionsUxState.Content(itemCount = 3, isRefreshing = true), vm.uiState.value)
        assertEquals(2, interactor.calls)
    }

    // endregion

    // region navigation

    @Test
    fun `back goes through the callbacks`() = runMainTest {
        val vm = vm()
        val callbacks = RecordingCallbacks().also { vm.uiCallbacks = it }

        vm.onBackRequested()

        assertEquals(1, callbacks.backs)
    }

    @Test
    fun `a navigation decided before the callbacks attach is delivered when they do`() = runMainTest {
        val vm = vm()
        vm.onBackRequested()

        val callbacks = RecordingCallbacks().also { vm.uiCallbacks = it }

        assertEquals(1, callbacks.backs)
    }

    // endregion
}
