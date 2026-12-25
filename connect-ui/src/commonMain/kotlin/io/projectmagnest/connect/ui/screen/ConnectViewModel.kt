package io.projectmagnest.connect.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import io.projectmagnest.connect.domain.ConnectInteractor
import io.projectmagnest.connect.domain.ConnectProblem
import io.projectmagnest.connect.domain.FinishResult
import io.projectmagnest.connect.domain.StartResult
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd

/**
 * The address field and the sign-in that starts from it.
 *
 * The browser's answer arrives through the interactor, not through the screen: it also comes when Android ended the app meanwhile and
 * this ViewModel is a new one.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ConnectViewModel(private val interactor: ConnectInteractor) :
    BaseViewModel(),
    ConnectViewModelContract {

    /** @param isWaitingForBrowser the browser tab is open and has not answered. */
    private data class State(
        val address: String = "",
        val isBusy: Boolean = false,
        val isWaitingForBrowser: Boolean = false,
        val problem: ConnectProblem? = null,
        val notice: ConnectNotice? = null,
        val asksOtherUser: Boolean = false,
    ) : ViewModelState {
        fun toUxState() = ConnectUxState(address, isBusy, problem, notice, asksOtherUser)
    }

    private val mState = MutableStateFlow(State())

    override val uiState: StateFlow<ConnectUxState> = mState
        .map { it.toUxState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, mState.value.toUxState())

    private var hasStartedAgain = false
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

    init {
        viewModelScope.launch {
            val known = interactor.knownAddress() ?: return@launch
            // Whatever the user typed meanwhile wins.
            mState.upd { if (address.isEmpty()) copy(address = known) else this }
        }
        viewModelScope.launch { interactor.signInReturn.filterNotNull().collect { finish() } }
    }

    override fun onAddressChanged(address: String) {
        mState.upd { copy(address = address, problem = null, notice = null) }
    }

    override fun onConnect() {
        if (!mState.value.toUxState().canConnect) return
        mState.upd { copy(isBusy = true, problem = null, notice = null) }
        viewModelScope.launch {
            when (val result = interactor.startSignIn(mState.value.address)) {
                is StartResult.OpenPage -> {
                    mState.upd { copy(isBusy = false) }
                    navigate { open(result.url) }
                }
                is StartResult.NeedsHomeNetwork -> {
                    mState.upd { copy(isBusy = false) }
                    navigate { openHomeNetwork(result.address) }
                }
                is StartResult.Refused -> mState.upd { copy(isBusy = false, problem = result.problem) }
            }
        }
    }

    override fun onSignInAgain() {
        if (hasStartedAgain) return
        hasStartedAgain = true
        viewModelScope.launch {
            val known = interactor.knownAddress()
            // An answer that is already here belongs to a page that was opened before Android ended the app.
            if (known == null || interactor.signInReturn.value != null) return@launch
            mState.upd { if (address.isEmpty()) copy(address = known) else this }
            onConnect()
        }
    }

    override fun onHomeNetworkAllowed(address: String) {
        // What was typed is still there, unless Android ended the app meanwhile.
        mState.upd { if (this.address.isBlank()) copy(address = address) else this }
        onConnect()
    }

    override fun onOtherUserConfirmed() {
        if (!mState.value.asksOtherUser) return
        mState.upd { copy(asksOtherUser = false, isBusy = true) }
        viewModelScope.launch {
            if (interactor.confirmOtherUser() == FinishResult.Connected) {
                navigate { openConnected() }
            } else {
                mState.upd { copy(isBusy = false, notice = ConnectNotice.Failed) }
            }
        }
    }

    override fun onOtherUserDeclined() {
        interactor.declineOtherUser()
        mState.upd { copy(asksOtherUser = false, notice = ConnectNotice.Cancelled) }
    }

    override fun onResumed() {
        if (!mState.value.isWaitingForBrowser) return
        // The answer is delivered before the app comes to the front. Without one, the tab was closed.
        val wasClosed = interactor.signInReturn.value == null && !mState.value.isBusy
        mState.upd { copy(isWaitingForBrowser = false, notice = if (wasClosed) ConnectNotice.Cancelled else notice) }
    }

    private fun ConnectViewModelContract.UiCallbacks.open(url: String) {
        val isOpen = openSignInPage(url)
        mState.upd { copy(isWaitingForBrowser = isOpen, notice = if (isOpen) null else ConnectNotice.NoBrowser) }
    }

    private suspend fun finish() {
        val before = mState.value
        mState.upd { copy(isBusy = true, problem = null, notice = null) }
        when (interactor.finishSignIn()) {
            FinishResult.Connected -> navigate { openConnected() }
            FinishResult.OtherUser -> mState.upd { copy(isBusy = false, asksOtherUser = true) }
            FinishResult.Cancelled -> mState.upd { copy(isBusy = false, notice = ConnectNotice.Cancelled) }
            FinishResult.Failed -> mState.upd { copy(isBusy = false, notice = ConnectNotice.Failed) }
            FinishResult.NotOurs -> mState.value = before
        }
    }

    private fun navigate(navigation: ConnectViewModelContract.UiCallbacks.() -> Unit) {
        val callbacks = uiCallbacks
        if (callbacks == null) pendingNavigation = navigation else callbacks.navigation()
    }
}
