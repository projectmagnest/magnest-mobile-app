package io.projectmagnest.settings.ui.screen

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.settings.domain.AddProblem
import io.projectmagnest.settings.domain.AddResult
import io.projectmagnest.settings.domain.AddressPlace
import io.projectmagnest.settings.domain.AddressStatus
import io.projectmagnest.settings.domain.ServerSettings
import io.projectmagnest.settings.domain.SettingsAddress
import io.projectmagnest.settings.domain.SettingsInteractor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettingsViewModelTest {

    private val home = SettingsAddress("home", "192.168.1.20:8080", AddressPlace.HomeNetwork, AddressStatus.InUse)
    private val away = SettingsAddress("away", "nas.tail1.ts.net", AddressPlace.Tailscale, AddressStatus.Idle)
    private val account = ServerSettings("192.168.1.20", "Alex", listOf(home, away), showsHomeHint = false)

    private val interactor = object : SettingsInteractor {
        override val server = MutableStateFlow<ServerSettings?>(account)
        val calls = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        var addResult: AddResult = AddResult.Added
        override val openUploads = MutableStateFlow(0)
        override val uploadsOnWifiOnly = MutableStateFlow<Boolean?>(null)
        override suspend fun setUploadsOnWifiOnly(isOn: Boolean) {
            uploadsOnWifiOnly.value = isOn
        }
        override suspend fun addAddress(typed: String): AddResult {
            calls += "add $typed"
            return addResult
        }
        override suspend fun removeAddress(id: String) {
            calls += "remove $id"
        }
        override suspend fun moveAddress(id: String, by: Int) {
            calls += "move $id $by"
        }
        override suspend fun dismissHomeHint() {
            calls += "dismiss hint"
        }
        override suspend fun signOut() {
            calls += "sign out"
            gate.await()
        }
        override suspend fun changeServer() {
            calls += "change server"
            gate.await()
        }
    }

    private class Callbacks : SettingsViewModelContract.UiCallbacks {
        val events = mutableListOf<String>()
        override fun openHomeNetwork(address: String) {
            events += "home network $address"
        }
        override fun onAddingDone() {
            events += "done"
        }
    }

    private val callbacks = Callbacks()
    private fun viewModel() = SettingsViewModel(interactor).also { it.uiCallbacks = callbacks }

    private fun SettingsViewModel.add(address: String) {
        onAddAddress()
        onNewAddressChanged(address)
        onNewAddressConfirmed()
    }

    @Test
    fun `leaving happens once whichever button is pressed`() = runMainTest {
        val vm = viewModel()
        vm.onSignOut()
        vm.onSignOut()
        vm.onChangeServer()
        assertEquals(true, vm.uiState.value.isSigningOut)

        interactor.gate.complete(Unit)

        assertEquals(listOf("sign out"), interactor.calls)
        assertEquals(false, vm.uiState.value.isSigningOut)
    }

    @Test
    fun `wi-fi only shows what is stored`() = runMainTest {
        val vm = viewModel()
        assertNull(vm.uiState.value.uploadsOnWifiOnly)
        interactor.uploadsOnWifiOnly.value = false

        vm.onUploadsOnWifiOnlyChange(true)

        assertEquals(true, vm.uiState.value.uploadsOnWifiOnly)
    }

    @Test
    fun `signing out asks first while images wait`() = runMainTest {
        interactor.openUploads.value = 3
        val vm = viewModel()
        vm.onSignOut()
        assertEquals(true, vm.uiState.value.asksSignOut)
        assertEquals(3, vm.uiState.value.openUploads)
        vm.onSignOutDismissed()
        assertEquals(emptyList(), interactor.calls)

        vm.onSignOut()
        vm.onSignOutConfirmed()
        vm.onSignOutConfirmed()

        assertEquals(listOf("sign out"), interactor.calls)
        assertEquals(false, vm.uiState.value.asksSignOut)
    }

    @Test
    fun `changing the server asks first`() = runMainTest {
        val vm = viewModel()
        vm.onChangeServerConfirmed()
        vm.onChangeServer()
        assertEquals(true, vm.uiState.value.asksChangeServer)
        vm.onChangeServerDismissed()
        assertEquals(false, vm.uiState.value.asksChangeServer)
        assertEquals(emptyList(), interactor.calls)

        vm.onChangeServer()
        vm.onChangeServerConfirmed()
        vm.onChangeServerConfirmed()

        assertEquals(listOf("change server"), interactor.calls)
        assertEquals(false, vm.uiState.value.asksChangeServer)
        assertEquals(true, vm.uiState.value.isChangingServer)
    }

    @Test
    fun `nothing is asked while signing out`() = runMainTest {
        val vm = viewModel()
        vm.onSignOut()
        vm.onChangeServer()
        assertEquals(false, vm.uiState.value.asksChangeServer)
    }

    @Test
    fun `the menu offers only what is possible`() = runMainTest {
        val vm = viewModel()
        vm.onAddressMenu(home)
        assertEquals(AddressMenuUxState(home, canMoveUp = false, canMoveDown = true, canRemove = true), vm.uiState.value.menu)
        vm.onMoveDown()
        assertNull(vm.uiState.value.menu)

        vm.onAddressMenu(away)
        assertEquals(AddressMenuUxState(away, canMoveUp = true, canMoveDown = false, canRemove = true), vm.uiState.value.menu)
        vm.onMoveUp()
        vm.onAddressMenu(away)
        vm.onRemove()

        assertEquals(listOf("move home 1", "move away -1", "remove away"), interactor.calls)
    }

    @Test
    fun `a single address cannot be changed`() = runMainTest {
        interactor.server.value = account.copy(addresses = listOf(home))
        assertEquals(false, viewModel().uiState.value.canEditAddresses)
    }

    @Test
    fun `a refused address stays in the dialog until it is changed`() = runMainTest {
        interactor.addResult = AddResult.Refused(AddProblem.OtherServer)
        val vm = viewModel()
        vm.add("other")
        assertEquals(AddAddressUxState("other", problem = AddAddressProblem.Refused(AddProblem.OtherServer)), vm.uiState.value.adding)

        vm.onNewAddressChanged("mine")
        assertEquals(AddAddressUxState("mine"), vm.uiState.value.adding)
        interactor.addResult = AddResult.Added
        vm.onNewAddressConfirmed()

        assertNull(vm.uiState.value.adding)
        assertEquals(listOf("done"), callbacks.events)
    }

    @Test
    fun `a home address asks for the home network once and is tried again on the way back`() = runMainTest {
        interactor.addResult = AddResult.NeedsHomeNetwork("192.168.1.30")
        val vm = viewModel()
        vm.onResumed()
        vm.add("192.168.1.30")
        assertEquals(listOf("home network 192.168.1.30"), callbacks.events)

        vm.onResumed()
        assertEquals(AddAddressProblem.HomeNetworkNotAllowed, vm.uiState.value.adding?.problem)
        vm.onResumed()

        assertEquals(listOf("add 192.168.1.30", "add 192.168.1.30"), interactor.calls)
        assertEquals(1, callbacks.events.size)
    }
}
