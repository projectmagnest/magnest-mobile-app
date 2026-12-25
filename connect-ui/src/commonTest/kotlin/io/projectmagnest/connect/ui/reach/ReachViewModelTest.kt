package io.projectmagnest.connect.ui.reach

import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.connect.domain.AddressPlace
import io.projectmagnest.connect.domain.ReachInteractor
import io.projectmagnest.connect.domain.ReachState
import io.projectmagnest.connect.domain.TriedAddress
import io.projectmagnest.connect.domain.TriedResult
import io.projectmagnest.coretesting.runMainTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ReachViewModelTest {

    private val tried = listOf(TriedAddress("nas.tail1.ts.net", AddressPlace.Tailscale, TriedResult.TailscaleOff))

    private val interactor = object : ReachInteractor {
        override val state = MutableStateFlow<ReachState>(ReachState.Lost(tried, canTurnOnTailscale = true))
        val calls = mutableListOf<String>()
        override fun tryAgain() {
            calls += "try again"
        }
        override fun turnOnTailscale() {
            calls += "turn on"
        }
    }

    private class Callbacks : ReachViewModelContract.UiCallbacks {
        var closed = 0
        override fun close() {
            closed++
        }
    }

    @Test
    fun `the last result stays while the addresses are tried again`() = runMainTest {
        val vm = ReachViewModel(interactor)
        assertEquals(ReachUxState(tried, canTurnOnTailscale = true), vm.uiState.value)

        vm.onTryAgain()
        interactor.state.value = ReachState.Checking

        assertEquals(listOf("try again"), interactor.calls)
        assertEquals(ReachUxState(tried, isChecking = true, canTurnOnTailscale = true), vm.uiState.value)
    }

    @Test
    fun `it closes once when the server is reached also when no screen was there at that moment`() = runMainTest {
        val vm = ReachViewModel(interactor)
        interactor.state.value = ReachState.Settled
        val callbacks = Callbacks()

        repeat(2) { vm.uiCallbacks = callbacks }

        assertEquals(1, callbacks.closed)
    }

    @Test
    fun `turning on Tailscale goes back to the library`() = runMainTest {
        val callbacks = Callbacks()
        val vm = ReachViewModel(interactor).also { it.uiCallbacks = callbacks }

        vm.onTurnOnTailscale()

        assertEquals(listOf("turn on"), interactor.calls)
        assertEquals(1, callbacks.closed)
    }
}
