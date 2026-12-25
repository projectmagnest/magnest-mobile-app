package io.projectmagnest.uploadqueue

import kotlinx.coroutines.flow.StateFlow

/** What the user decided about sending. It belongs to the phone, not to an account, and stays after signing out. */
interface UploadSettings {

    /** Images wait until the phone is on Wi-Fi (MOB-IMG-11). `null` until it was read: nothing may be sent before. */
    val wifiOnly: StateFlow<Boolean?>

    suspend fun setWifiOnly(isOn: Boolean)
}
