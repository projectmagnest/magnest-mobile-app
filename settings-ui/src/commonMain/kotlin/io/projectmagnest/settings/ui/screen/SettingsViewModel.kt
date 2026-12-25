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
import io.projectmagnest.settings.domain.SettingsInteractor

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class SettingsViewModel(private val interactor: SettingsInteractor) :
    BaseViewModel(),
    SettingsViewModelContract {

    private data class State(val isSigningOut: Boolean = false) : ViewModelState

    private val mState = MutableStateFlow(State())

    override val uiState: StateFlow<SettingsUxState> = combine(mState, interactor.account) { state, account ->
        SettingsUxState(account?.server.orEmpty(), account?.userName.orEmpty(), state.isSigningOut)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUxState())

    override fun onSignOut() {
        if (mState.value.isSigningOut) return
        mState.upd { copy(isSigningOut = true) }
        viewModelScope.launch {
            // The host leads to the connect screen as soon as the session has ended.
            interactor.signOut()
            mState.upd { copy(isSigningOut = false) }
        }
    }
}
