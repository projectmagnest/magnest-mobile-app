package io.projectmagnest.settings.ui.screen

import kotlinx.coroutines.flow.StateFlow

data class SettingsUxState(val server: String = "", val userName: String = "", val isSigningOut: Boolean = false)

interface SettingsViewModelContract {
    val uiState: StateFlow<SettingsUxState>

    fun onSignOut()
}
