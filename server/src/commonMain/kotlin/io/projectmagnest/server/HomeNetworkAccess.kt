package io.projectmagnest.server

import kotlinx.coroutines.flow.StateFlow

/**
 * Whether the phone lets the app reach devices in the home network (MOB-CONN-4). Android asks the user for it since version 17; without
 * it a connection to such a device does not fail, it only runs into its time-out.
 */
interface HomeNetworkAccess {

    /** `true` also where the phone does not ask. */
    val isAllowed: StateFlow<Boolean>

    /** Reads the answer again. Nothing tells the app about it, so call this after asking and after a visit to the settings. */
    fun refresh()
}
