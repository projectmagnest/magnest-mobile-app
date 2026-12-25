package io.projectmagnest.connect.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import io.projectmagnest.connect.domain.ConnectInteractor
import io.projectmagnest.connect.domain.ConnectResult
import io.projectmagnest.connect.domain.ConnectSummary
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd
import io.projectmagnest.libcommon.logging.Reporter

/**
 * The connect entry screen.
 *
 * - **One source of truth**: the private [State], changed only through `mState.upd { copy(…) }` and projected
 *   to [ConnectUxState] in one place, [State.toUxState].
 * - **A failed refresh keeps the content**: the full-body failure appears only when there is nothing to show;
 *   otherwise the failure becomes a dismissible notice.
 * - **One load in flight**: a new load cancels the previous one.
 * - **Navigation decided before the screen attached is not lost**: it is buffered and delivered when
 *   [uiCallbacks] is set.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ConnectViewModel(
    private val interactor: ConnectInteractor,
) : BaseViewModel(),
    ConnectViewModelContract {

    private data class State(
        val summary: ConnectSummary? = null,
        val isLoading: Boolean = true,
        val isRefreshing: Boolean = false,
        val failed: Boolean = false,
        val notice: ConnectNotice? = null,
    ) : ViewModelState {
        fun toUxState(): ConnectUxState = when {
            summary != null -> ConnectUxState.Content(
                itemCount = summary.itemCount,
                isRefreshing = isRefreshing,
                notice = notice,
            )
            failed && !isLoading -> ConnectUxState.Failure
            else -> ConnectUxState.Loading
        }
    }

    private val mState = MutableStateFlow(State())

    override val uiState: StateFlow<ConnectUxState> = mState
        .map { it.toUxState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, mState.value.toUxState())

    private var pendingNavigation: (ConnectViewModelContract.UiCallbacks.() -> Unit)? = null

    override var uiCallbacks: ConnectViewModelContract.UiCallbacks? = null
        set(value) {
            field = value
            if (value != null) {
                pendingNavigation?.let { navigation ->
                    pendingNavigation = null
                    value.navigation()
                }
            }
        }

    private var loadJob: Job? = null

    init {
        load(userInitiated = false)
    }

    // region intents

    override fun onRetry() {
        mState.upd { copy(isLoading = true, failed = false) }
        load(userInitiated = false)
    }

    override fun onRefresh() {
        if (mState.value.isRefreshing) return
        mState.upd { copy(isRefreshing = true) }
        load(userInitiated = true)
    }

    override fun onNoticeDismissed() {
        mState.upd { copy(notice = null) }
    }

    override fun onBackRequested() = navigate { goBack() }

    // endregion

    private fun load(userInitiated: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            when (val result = interactor.loadSummary()) {
                is ConnectResult.Success -> mState.upd {
                    copy(summary = result.summary, isLoading = false, isRefreshing = false, failed = false)
                }
                ConnectResult.Unavailable -> {
                    Reporter.debug("summary unavailable (userInitiated=$userInitiated)", where = logTag)
                    mState.upd {
                        copy(
                            isLoading = false,
                            isRefreshing = false,
                            failed = true,
                            // Only a refresh the user asked for reports its failure; content stays on screen.
                            notice = if (userInitiated && summary != null) ConnectNotice.RefreshFailed else notice,
                        )
                    }
                }
            }
        }
    }

    private fun navigate(navigation: ConnectViewModelContract.UiCallbacks.() -> Unit) {
        val callbacks = uiCallbacks
        if (callbacks == null) pendingNavigation = navigation else callbacks.navigation()
    }
}
