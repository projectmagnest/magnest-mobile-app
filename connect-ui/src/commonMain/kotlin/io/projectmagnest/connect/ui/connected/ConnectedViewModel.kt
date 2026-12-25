package io.projectmagnest.connect.ui.connected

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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import io.projectmagnest.connect.domain.ConnectInteractor
import io.projectmagnest.libui.base.BaseViewModel

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ConnectedViewModel(interactor: ConnectInteractor) :
    BaseViewModel(),
    ConnectedViewModelContract {

    private val hintDismissed = MutableStateFlow(false)

    override val uiState: StateFlow<ConnectedUxState> =
        combine(interactor.connectedServer.filterNotNull(), hintDismissed) { server, dismissed ->
            ConnectedUxState(server.host, server.userName.orEmpty(), server.address, showsHomeHint = server.onlyAtHome && !dismissed)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ConnectedUxState())

    override fun onHintDismissed() {
        hintDismissed.value = true
    }
}
