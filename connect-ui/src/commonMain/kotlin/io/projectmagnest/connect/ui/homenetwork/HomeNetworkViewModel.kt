package io.projectmagnest.connect.ui.homenetwork

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import io.projectmagnest.connect.domain.HomeNetworkInteractor
import io.projectmagnest.connect.domain.HomeNetworkState
import io.projectmagnest.connect.ui.api.ConnectRoutes
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd

/** Explains Android's question about the home network, and helps when the answer was "no" (MOB-CONN-4). */
@AssistedInject
class HomeNetworkViewModel(@Assisted savedStateHandle: SavedStateHandle, private val interactor: HomeNetworkInteractor) :
    BaseViewModel(),
    HomeNetworkViewModelContract {

    /** @param access `null` until it was read. */
    private data class State(val address: String, val access: HomeNetworkState? = null) : ViewModelState {
        fun toUxState(): HomeNetworkUxState = when (access) {
            // "Allowed" leaves the screen, so there is nothing to show for it.
            null, HomeNetworkState.Allowed -> HomeNetworkUxState.Loading
            HomeNetworkState.NotAsked -> HomeNetworkUxState.Explanation
            HomeNetworkState.Refused -> HomeNetworkUxState.Refused(address)
        }
    }

    private val mState = MutableStateFlow(State(savedStateHandle.get<String>(ConnectRoutes.ARG_ADDRESS).orEmpty()))

    override val uiState: StateFlow<HomeNetworkUxState> = mState
        .map { it.toUxState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, mState.value.toUxState())

    override var uiCallbacks: HomeNetworkViewModelContract.UiCallbacks? = null
        set(value) {
            field = value
            leaveWhenAllowed()
        }

    private var hasLeft = false

    override fun onAnswered() {
        viewModelScope.launch {
            interactor.onAnswered()
            read()
        }
    }

    override fun onResumed() {
        viewModelScope.launch { read() }
    }

    private suspend fun read() {
        val now = interactor.state()
        // The answer and the return to the screen come together: the slower of the two must not bring the explanation back.
        mState.upd { if (now == HomeNetworkState.NotAsked && access != null) this else copy(access = now) }
        leaveWhenAllowed()
    }

    private fun leaveWhenAllowed() {
        val callbacks = uiCallbacks ?: return
        if (hasLeft || mState.value.access != HomeNetworkState.Allowed) return
        hasLeft = true
        callbacks.onAllowed(mState.value.address)
    }

    @AssistedFactory
    @ViewModelAssistedFactoryKey(HomeNetworkViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): HomeNetworkViewModel = create(extras.createSavedStateHandle())
        fun create(savedStateHandle: SavedStateHandle): HomeNetworkViewModel
    }
}
