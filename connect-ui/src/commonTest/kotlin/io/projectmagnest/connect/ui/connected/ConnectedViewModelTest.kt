package io.projectmagnest.connect.ui.connected

import io.projectmagnest.connect.domain.ConnectedServer
import io.projectmagnest.connect.ui.screen.FakeConnectInteractor
import io.projectmagnest.coretesting.runMainTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** MOB-CONN-1 and 5: server, user and the hint about addresses that work only at home. */
class ConnectedViewModelTest {

    private val interactor = FakeConnectInteractor()

    @Test
    fun `server and user are shown and the hint can be dismissed`() = runMainTest {
        interactor.connectedServer.value = ConnectedServer("192.168.1.20", "192.168.1.20:8080", "Alex", onlyAtHome = true)
        val vm = ConnectedViewModel(interactor)
        assertEquals(ConnectedUxState("192.168.1.20", "Alex", "192.168.1.20:8080", showsHomeHint = true), vm.uiState.value)

        vm.onHintDismissed()

        assertFalse(vm.uiState.value.showsHomeHint)
    }

    @Test
    fun `there is no hint when an address works away from home`() = runMainTest {
        interactor.connectedServer.value = ConnectedServer("nas.ts.net", "nas.ts.net", "Alex", onlyAtHome = false)

        assertFalse(ConnectedViewModel(interactor).uiState.value.showsHomeHint)
    }
}
