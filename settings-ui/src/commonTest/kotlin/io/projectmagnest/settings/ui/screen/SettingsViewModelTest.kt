package io.projectmagnest.settings.ui.screen

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.settings.domain.Account
import io.projectmagnest.settings.domain.SettingsInteractor
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsViewModelTest {

    private val interactor = object : SettingsInteractor {
        override val account = MutableStateFlow<Account?>(Account("192.168.1.20", "Alex"))
        val gate = CompletableDeferred<Unit>()
        var signOuts = 0
        override suspend fun signOut() {
            signOuts++
            gate.await()
            account.value = null
        }
    }

    @Test
    fun `it shows the account and signs out once`() = runMainTest {
        val vm = SettingsViewModel(interactor)
        assertEquals(SettingsUxState("192.168.1.20", "Alex"), vm.uiState.value)

        vm.onSignOut()
        vm.onSignOut()
        assertEquals(SettingsUxState("192.168.1.20", "Alex", isSigningOut = true), vm.uiState.value)
        interactor.gate.complete(Unit)

        assertEquals(1, interactor.signOuts)
        assertEquals(SettingsUxState(), vm.uiState.value)
    }
}
