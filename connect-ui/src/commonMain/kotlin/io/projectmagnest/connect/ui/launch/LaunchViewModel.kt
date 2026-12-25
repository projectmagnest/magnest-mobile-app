package io.projectmagnest.connect.ui.launch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import io.projectmagnest.connect.domain.LaunchDestination
import io.projectmagnest.connect.domain.LaunchInteractor
import io.projectmagnest.libui.base.BaseViewModel

/** Leaves after [MIN_MILLIS], or when the app is ready if that takes longer, but in any case after [MAX_MILLIS]. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class LaunchViewModel(private val interactor: LaunchInteractor) :
    BaseViewModel(),
    LaunchViewModelContract {

    override val uiState: StateFlow<LaunchUxState> = interactor.status
        .map(::LaunchUxState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, LaunchUxState())

    private var isShown = false
    private var destination: LaunchDestination? = null

    override var uiCallbacks: LaunchViewModelContract.UiCallbacks? = null
        set(value) {
            field = value
            leaveWhenDone()
        }

    override fun onShown() {
        if (isShown) return
        isShown = true
        viewModelScope.launch {
            val minimum = launch { delay(MIN_MILLIS) }
            withTimeoutOrNull(MAX_MILLIS) { interactor.awaitReady() }
            minimum.join()
            destination = interactor.destination()
            leaveWhenDone()
        }
    }

    private fun leaveWhenDone() {
        val callbacks = uiCallbacks ?: return
        val target = destination ?: return
        destination = null
        when (target) {
            LaunchDestination.Content -> callbacks.openContent()
            LaunchDestination.Connect -> callbacks.openConnect()
        }
    }

    internal companion object {
        const val MIN_MILLIS = 2_000L

        /** Only what is stored on the phone is read, so this is for a phone in trouble. The next screen shows its own loading. */
        const val MAX_MILLIS = 5_000L
    }
}
