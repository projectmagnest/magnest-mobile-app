package io.projectmagnest.settings.ui.screen

import kotlinx.coroutines.flow.StateFlow
import io.projectmagnest.settings.domain.AddProblem
import io.projectmagnest.settings.domain.SettingsAddress

/** The dialog "Add an address". */
data class AddAddressUxState(val address: String = "", val isBusy: Boolean = false, val problem: AddAddressProblem? = null)

sealed interface AddAddressProblem {
    data class Refused(val problem: AddProblem) : AddAddressProblem

    /** The user was asked for access to the home network and did not give it. */
    data object HomeNetworkNotAllowed : AddAddressProblem
}

/** What the menu of an address offers. */
data class AddressMenuUxState(val address: SettingsAddress, val canMoveUp: Boolean, val canMoveDown: Boolean, val canRemove: Boolean)

/**
 * @param userName `null` hides the line.
 * @param canEditAddresses `false` for a single address: it can be neither moved nor removed.
 */
data class SettingsUxState(
    val server: String = "",
    val userName: String? = null,
    val addresses: List<SettingsAddress> = emptyList(),
    val canEditAddresses: Boolean = false,
    val showsHomeHint: Boolean = false,
    val menu: AddressMenuUxState? = null,
    val adding: AddAddressUxState? = null,
    val openUploads: Int = 0,
    /** `null`: not known yet. */
    val uploadsOnWifiOnly: Boolean? = null,
    val asksSignOut: Boolean = false,
    val asksChangeServer: Boolean = false,
    val isSigningOut: Boolean = false,
    val isChangingServer: Boolean = false,
)

interface SettingsViewModelContract {

    interface UiCallbacks {
        /** Explains and asks for access to the home network. */
        fun openHomeNetwork(address: String)

        /** The dialog was closed, with or without a new address. */
        fun onAddingDone()
    }

    val uiState: StateFlow<SettingsUxState>
    var uiCallbacks: UiCallbacks?

    fun onResumed()

    fun onAddAddress()
    fun onNewAddressChanged(address: String)
    fun onNewAddressConfirmed()
    fun onAddingDismissed()

    fun onAddressMenu(address: SettingsAddress)
    fun onAddressMenuDismissed()
    fun onMoveUp()
    fun onMoveDown()
    fun onRemove()

    fun onHintDismissed()

    fun onUploadsOnWifiOnlyChange(isOn: Boolean)

    /** Asks first when images would be lost. */
    fun onSignOut()
    fun onSignOutConfirmed()
    fun onSignOutDismissed()

    /** Asks first: it removes every address and the kept library. */
    fun onChangeServer()
    fun onChangeServerConfirmed()
    fun onChangeServerDismissed()
}
