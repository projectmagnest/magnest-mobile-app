package io.projectmagnest.connect.ui.launch

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import io.projectmagnest.connect.domain.LaunchDestination
import io.projectmagnest.connect.domain.LaunchInteractor
import io.projectmagnest.connect.domain.LaunchStatus
import io.projectmagnest.coretesting.runMainTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-CONN-12: at least two seconds, longer only while the app itself is not ready. */
@OptIn(ExperimentalCoroutinesApi::class)
class LaunchViewModelTest {

    private val interactor = object : LaunchInteractor {
        override val status = MutableStateFlow<LaunchStatus>(LaunchStatus.Connecting("192.168.1.20"))
        val ready = CompletableDeferred<Unit>()
        var target = LaunchDestination.Content
        override suspend fun awaitReady() = ready.await()
        override suspend fun destination() = target
    }

    private class Callbacks : LaunchViewModelContract.UiCallbacks {
        val opened = mutableListOf<String>()
        override fun openContent() {
            opened += "content"
        }
        override fun openConnect() {
            opened += "connect"
        }
    }

    private val callbacks = Callbacks()
    private fun viewModel() = LaunchViewModel(interactor).also { it.uiCallbacks = callbacks }

    @Test
    fun `it stays two seconds from the moment it is seen`() = runMainTest {
        interactor.ready.complete(Unit)
        val vm = viewModel()
        assertEquals(LaunchUxState(LaunchStatus.Connecting("192.168.1.20")), vm.uiState.value)
        advanceTimeBy(5_000)
        assertEquals(emptyList(), callbacks.opened)

        vm.onShown()
        advanceTimeBy(1_000)
        vm.onShown()
        advanceTimeBy(999)
        assertEquals(emptyList(), callbacks.opened)
        advanceTimeBy(2)
        assertEquals(listOf("content"), callbacks.opened)
    }

    @Test
    fun `it stays longer only until the app is ready`() = runMainTest {
        interactor.target = LaunchDestination.Connect
        viewModel().onShown()
        advanceTimeBy(3_000)
        assertEquals(emptyList(), callbacks.opened)

        interactor.ready.complete(Unit)
        advanceTimeBy(1)

        assertEquals(listOf("connect"), callbacks.opened)
    }

    @Test
    fun `an app that never gets ready opens all the same`() = runMainTest {
        viewModel().onShown()
        advanceTimeBy(LaunchViewModel.MAX_MILLIS + 1)

        assertEquals(listOf("content"), callbacks.opened)
    }

    @Test
    fun `a screen that comes back late still leaves once`() = runMainTest {
        interactor.ready.complete(Unit)
        val vm = viewModel()
        vm.onShown()
        vm.uiCallbacks = null
        advanceTimeBy(3_000)

        repeat(2) { vm.uiCallbacks = callbacks }

        assertEquals(listOf("content"), callbacks.opened)
    }
}
