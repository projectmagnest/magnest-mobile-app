package io.projectmagnest.trash.ui.screen

import kotlinx.coroutines.CompletableDeferred
import kotlin.test.assertEquals
import kotlin.test.Test
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.trash.domain.TrashResult
import io.projectmagnest.trash.domain.TrashSummary

class TrashViewModelTest {

    private val interactor = FakeTrashInteractor()

    private class RecordingCallbacks : TrashViewModelContract.UiCallbacks {
        var backs = 0
        override fun goBack() {
            backs++
        }
    }

    private fun vm() = TrashViewModel(interactor)

    // region loading

    @Test
    fun `shows loading until the first load answers`() = runMainTest {
        interactor.gate = CompletableDeferred()
        val vm = vm()

        assertEquals(TrashUxState.Loading, vm.uiState.value)

        interactor.gate!!.complete(TrashResult.Success(TrashSummary(itemCount = 2)))
        assertEquals(TrashUxState.Content(itemCount = 2), vm.uiState.value)
    }

    @Test
    fun `a first load that fails shows the failure body and retry recovers`() = runMainTest {
        interactor.result = TrashResult.Unavailable
        val vm = vm()
        assertEquals(TrashUxState.Failure, vm.uiState.value)

        interactor.result = TrashResult.Success(TrashSummary(itemCount = 1))
        vm.onRetry()

        assertEquals(TrashUxState.Content(itemCount = 1), vm.uiState.value)
        assertEquals(2, interactor.calls)
    }

    // endregion

    // region refresh

    @Test
    fun `a failed refresh keeps the content and raises a dismissible notice`() = runMainTest {
        val vm = vm()
        interactor.result = TrashResult.Unavailable

        vm.onRefresh()

        assertEquals(
            TrashUxState.Content(itemCount = 3, notice = TrashNotice.RefreshFailed),
            vm.uiState.value,
        )

        vm.onNoticeDismissed()
        assertEquals(TrashUxState.Content(itemCount = 3), vm.uiState.value)
    }

    @Test
    fun `a refresh in flight shows the spinner and ignores a second refresh`() = runMainTest {
        val vm = vm()
        interactor.gate = CompletableDeferred()

        vm.onRefresh()
        vm.onRefresh()

        assertEquals(TrashUxState.Content(itemCount = 3, isRefreshing = true), vm.uiState.value)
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
