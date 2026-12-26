package io.projectmagnest.collections.ui.screen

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
import io.projectmagnest.collections.domain.CollectionsInteractor
import io.projectmagnest.collections.domain.CollectionsResult
import io.projectmagnest.collections.domain.CollectionsSummary
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd
import io.projectmagnest.libcommon.logging.Reporter

/**
 * The collections entry screen.
 *
 * - **One source of truth**: the private [State], changed only through `mState.upd { copy(…) }` and projected
 *   to [CollectionsUxState] in one place, [State.toUxState].
 * - **A failed refresh keeps the content**: the full-body failure appears only when there is nothing to show;
 *   otherwise the failure becomes a dismissible notice.
 * - **One load in flight**: a new load cancels the previous one.
 * - **Navigation decided before the screen attached is not lost**: it is buffered and delivered when
 *   [uiCallbacks] is set.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class CollectionsViewModel(
    private val interactor: CollectionsInteractor,
) : BaseViewModel(),
    CollectionsViewModelContract {

    private data class State(
        val summary: CollectionsSummary? = null,
        val isLoading: Boolean = true,
        val isRefreshing: Boolean = false,
        val failed: Boolean = false,
        val notice: CollectionsNotice? = null,
    ) : ViewModelState {
        fun toUxState(): CollectionsUxState = when {
            summary != null -> CollectionsUxState.Content(
                itemCount = summary.itemCount,
                isRefreshing = isRefreshing,
                notice = notice,
            )
            failed && !isLoading -> CollectionsUxState.Failure
            else -> CollectionsUxState.Loading
        }
    }

    private val mState = MutableStateFlow(State())

    override val uiState: StateFlow<CollectionsUxState> = mState
        .map { it.toUxState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, mState.value.toUxState())

    private var pendingNavigation: (CollectionsViewModelContract.UiCallbacks.() -> Unit)? = null

    override var uiCallbacks: CollectionsViewModelContract.UiCallbacks? = null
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
                is CollectionsResult.Success -> mState.upd {
                    copy(summary = result.summary, isLoading = false, isRefreshing = false, failed = false)
                }
                CollectionsResult.Unavailable -> {
                    Reporter.debug("summary unavailable (userInitiated=$userInitiated)", where = logTag)
                    mState.upd {
                        copy(
                            isLoading = false,
                            isRefreshing = false,
                            failed = true,
                            // Only a refresh the user asked for reports its failure; content stays on screen.
                            notice = if (userInitiated && summary != null) CollectionsNotice.RefreshFailed else notice,
                        )
                    }
                }
            }
        }
    }

    private fun navigate(navigation: CollectionsViewModelContract.UiCallbacks.() -> Unit) {
        val callbacks = uiCallbacks
        if (callbacks == null) pendingNavigation = navigation else callbacks.navigation()
    }
}
