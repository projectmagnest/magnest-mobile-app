package io.projectmagnest.connect.ui.reach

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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import io.projectmagnest.connect.domain.ReachInteractor
import io.projectmagnest.connect.domain.ReachState
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd

/** Which addresses were tried and why each did not work. Leaves by itself when there is nothing left to explain. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ReachViewModel(private val interactor: ReachInteractor) :
    BaseViewModel(),
    ReachViewModelContract {

    private data class State(val shown: ReachUxState = ReachUxState(), val isDone: Boolean = false) : ViewModelState

    private val mState = MutableStateFlow(State())

    override val uiState: StateFlow<ReachUxState> = mState
        .map { it.shown }
        .stateIn(viewModelScope, SharingStarted.Eagerly, mState.value.shown)

    override var uiCallbacks: ReachViewModelContract.UiCallbacks? = null
        set(value) {
            field = value
            closeWhenDone()
        }

    init {
        viewModelScope.launch {
            interactor.state.collect { state ->
                when (state) {
                    ReachState.Checking -> mState.upd { copy(shown = shown.copy(isChecking = true)) }
                    is ReachState.Lost -> mState.upd {
                        copy(shown = ReachUxState(state.tried, canTurnOnTailscale = state.canTurnOnTailscale))
                    }
                    ReachState.Settled -> finish()
                }
            }
        }
    }

    override fun onTryAgain() = interactor.tryAgain()

    override fun onTurnOnTailscale() {
        interactor.turnOnTailscale()
        finish()
    }

    private fun finish() {
        mState.upd { copy(isDone = true) }
        closeWhenDone()
    }

    private fun closeWhenDone() {
        val callbacks = uiCallbacks ?: return
        if (!mState.value.isDone || hasClosed) return
        hasClosed = true
        callbacks.close()
    }

    private var hasClosed = false
}
