package io.projectmagnest.settings.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd
import io.projectmagnest.settings.domain.AddResult
import io.projectmagnest.settings.domain.ServerSettings
import io.projectmagnest.settings.domain.SettingsAddress
import io.projectmagnest.settings.domain.SettingsInteractor

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class SettingsViewModel(private val interactor: SettingsInteractor) :
    BaseViewModel(),
    SettingsViewModelContract {

    private enum class Leaving { SignOut, ChangeServer }

    /** @param asksHomeNetwork the user is on the page about the home network; what they typed is tried again when they are back. */
    private data class State(
        val menuFor: String? = null,
        val adding: AddAddressUxState? = null,
        val asksHomeNetwork: Boolean = false,
        val asksSignOut: Boolean = false,
        val asksChangeServer: Boolean = false,
        val leaving: Leaving? = null,
    ) : ViewModelState

    private val mState = MutableStateFlow(State())

    override val uiState: StateFlow<SettingsUxState> = combine(
        mState,
        interactor.server,
        interactor.openUploads,
        interactor.uploadsOnWifiOnly,
        ::toUxState,
    )
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUxState())

    override var uiCallbacks: SettingsViewModelContract.UiCallbacks? = null

    private fun toUxState(state: State, server: ServerSettings?, openUploads: Int, wifiOnly: Boolean?): SettingsUxState {
        val addresses = server?.addresses.orEmpty()
        val index = addresses.indexOfFirst { it.id == state.menuFor }
        return SettingsUxState(
            server = server?.host.orEmpty(),
            userName = server?.userName,
            addresses = addresses,
            canEditAddresses = addresses.size > 1,
            showsHomeHint = server?.showsHomeHint == true,
            menu = addresses.getOrNull(index)?.let {
                AddressMenuUxState(it, canMoveUp = index > 0, canMoveDown = index < addresses.lastIndex, canRemove = addresses.size > 1)
            },
            adding = state.adding,
            openUploads = openUploads,
            uploadsOnWifiOnly = wifiOnly,
            asksSignOut = state.asksSignOut,
            asksChangeServer = state.asksChangeServer,
            isSigningOut = state.leaving == Leaving.SignOut,
            isChangingServer = state.leaving == Leaving.ChangeServer,
        )
    }

    override fun onAddAddress() {
        mState.upd { if (adding == null) copy(adding = AddAddressUxState()) else this }
    }

    override fun onNewAddressChanged(address: String) {
        mState.upd { copy(adding = adding?.copy(address = address, problem = null)) }
    }

    override fun onNewAddressConfirmed() = add(mayAsk = true)

    override fun onResumed() {
        if (!mState.value.asksHomeNetwork) return
        mState.upd { copy(asksHomeNetwork = false) }
        add(mayAsk = false)
    }

    /** @param mayAsk leads to the page about the home network if it is needed; a second time would be a circle. */
    private fun add(mayAsk: Boolean) {
        val adding = mState.value.adding?.takeIf { !it.isBusy && it.address.isNotBlank() } ?: return
        mState.upd { copy(adding = adding.copy(isBusy = true, problem = null)) }
        viewModelScope.launch {
            val result = interactor.addAddress(adding.address)
            // Closed meanwhile: only a success still counts, and the list shows it.
            if (mState.value.adding == null) return@launch
            when (result) {
                AddResult.Added -> closeDialog()
                is AddResult.Refused -> refuse(AddAddressProblem.Refused(result.problem))
                is AddResult.NeedsHomeNetwork -> {
                    val callbacks = uiCallbacks
                    if (mayAsk && callbacks != null) {
                        mState.upd { copy(adding = this.adding?.copy(isBusy = false), asksHomeNetwork = true) }
                        callbacks.openHomeNetwork(result.address)
                    } else {
                        refuse(AddAddressProblem.HomeNetworkNotAllowed)
                    }
                }
            }
        }
    }

    private fun refuse(problem: AddAddressProblem) = mState.upd { copy(adding = adding?.copy(isBusy = false, problem = problem)) }

    override fun onAddingDismissed() = closeDialog()

    private fun closeDialog() {
        mState.upd { copy(adding = null, asksHomeNetwork = false) }
        uiCallbacks?.onAddingDone()
    }

    override fun onAddressMenu(address: SettingsAddress) = mState.upd { copy(menuFor = address.id) }

    override fun onAddressMenuDismissed() = mState.upd { copy(menuFor = null) }

    override fun onMoveUp() = change { interactor.moveAddress(it, by = -1) }

    override fun onMoveDown() = change { interactor.moveAddress(it, by = 1) }

    override fun onRemove() = change { interactor.removeAddress(it) }

    private fun change(action: suspend (id: String) -> Unit) {
        val id = mState.value.menuFor ?: return
        onAddressMenuDismissed()
        viewModelScope.launch { action(id) }
    }

    override fun onHintDismissed() {
        viewModelScope.launch { interactor.dismissHomeHint() }
    }

    override fun onUploadsOnWifiOnlyChange(isOn: Boolean) {
        viewModelScope.launch { interactor.setUploadsOnWifiOnly(isOn) }
    }

    override fun onSignOut() {
        if (uiState.value.openUploads > 0) mState.upd { if (leaving == null) copy(asksSignOut = true) else this } else signOut()
    }

    override fun onSignOutDismissed() = mState.upd { copy(asksSignOut = false) }

    override fun onSignOutConfirmed() {
        if (!mState.value.asksSignOut) return
        onSignOutDismissed()
        signOut()
    }

    private fun signOut() = leave(Leaving.SignOut) { interactor.signOut() }

    override fun onChangeServer() = mState.upd { if (leaving == null) copy(asksChangeServer = true) else this }

    override fun onChangeServerDismissed() = mState.upd { copy(asksChangeServer = false) }

    override fun onChangeServerConfirmed() {
        if (!mState.value.asksChangeServer) return
        onChangeServerDismissed()
        leave(Leaving.ChangeServer) { interactor.changeServer() }
    }

    /** The host leads to the connect screen as soon as the session has ended. */
    private fun leave(leaving: Leaving, action: suspend () -> Unit) {
        if (mState.value.leaving != null) return
        mState.upd { copy(leaving = leaving) }
        viewModelScope.launch {
            action()
            mState.upd { copy(leaving = null) }
        }
    }
}
