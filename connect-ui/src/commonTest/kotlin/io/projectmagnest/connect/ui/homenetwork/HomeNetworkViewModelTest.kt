package io.projectmagnest.connect.ui.homenetwork

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import io.projectmagnest.connect.domain.HomeNetworkInteractor
import io.projectmagnest.connect.domain.HomeNetworkState
import io.projectmagnest.connect.ui.api.ConnectRoutes
import io.projectmagnest.coretesting.runMainTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-CONN-4: explain, ask once, and help when the answer was "no". */
class HomeNetworkViewModelTest {

    /** Stands in for the phone. */
    private class FakeHomeNetworkInteractor : HomeNetworkInteractor {
        var state = HomeNetworkState.NotAsked
        var gate: CompletableDeferred<Unit>? = null

        /** What the user answers. */
        var answer = HomeNetworkState.Refused

        override suspend fun state(): HomeNetworkState {
            val now = state
            gate?.await()
            return now
        }
        override suspend fun onAnswered() {
            state = answer
        }
    }

    private val interactor = FakeHomeNetworkInteractor()
    private val allowed = mutableListOf<String>()

    private fun vm() = HomeNetworkViewModel(SavedStateHandle(mapOf(ConnectRoutes.ARG_ADDRESS to "nas:8080")), interactor).also {
        it.uiCallbacks = object : HomeNetworkViewModelContract.UiCallbacks {
            override fun onAllowed(address: String) {
                allowed += address
            }
        }
    }

    @Test
    fun `it explains first and says which address cannot work after a no`() = runMainTest {
        val vm = vm()
        assertEquals(HomeNetworkUxState.Loading, vm.uiState.value)

        vm.onResumed()
        assertEquals(HomeNetworkUxState.Explanation, vm.uiState.value)

        vm.onAnswered()
        assertEquals(HomeNetworkUxState.Refused("nas:8080"), vm.uiState.value)
        assertEquals(emptyList(), allowed)
    }

    @Test
    fun `a yes goes on exactly once`() = runMainTest {
        interactor.answer = HomeNetworkState.Allowed
        val vm = vm()
        vm.onResumed()

        vm.onAnswered()
        vm.onResumed()

        assertEquals(listOf("nas:8080"), allowed)
    }

    @Test
    fun `allowing it later in the settings goes on`() = runMainTest {
        interactor.state = HomeNetworkState.Refused
        val vm = vm()
        vm.onResumed()

        interactor.state = HomeNetworkState.Allowed
        vm.onResumed()

        assertEquals(listOf("nas:8080"), allowed)
    }

    @Test
    fun `an old reading does not bring the explanation back`() = runMainTest {
        val vm = vm()
        val slow = CompletableDeferred<Unit>().also { interactor.gate = it }
        vm.onResumed()
        interactor.gate = null
        vm.onAnswered()

        slow.complete(Unit)

        assertEquals(HomeNetworkUxState.Refused("nas:8080"), vm.uiState.value)
    }
}
