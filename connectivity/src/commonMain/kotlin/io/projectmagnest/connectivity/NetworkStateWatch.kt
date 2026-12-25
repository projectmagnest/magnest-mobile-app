package io.projectmagnest.connectivity

import kotlinx.coroutines.flow.StateFlow

/**
 * The app's single source of truth for connectivity: inject it anywhere; one singleton, one probe at a time. Plain Kotlin, so a
 * second entry point (a share extension, a worker) reads it without the UI.
 */
interface NetworkStateWatch {

    /** Hot; always has a value. Watching starts when the watch is created. */
    val networkState: StateFlow<NetworkState>

    /** The current value, for one-off checks ("skip the remote call when clearly offline"). */
    fun getCurrentNetworkState(): NetworkState = networkState.value

    /**
     * Probe again now (a "Retry" button). Does **not** reset the current value: [networkState] keeps it until the
     * fresh result lands, so the UI does not flicker through UNKNOWN. A burst of calls costs one probe.
     */
    fun flush()
}
