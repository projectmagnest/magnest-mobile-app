package io.projectmagnest.connectivity.banner

import io.projectmagnest.connectivity.NetworkState

/** What the host shows about connectivity. */
enum class ConnectivityBanner { Offline, Restored }

/** What a state change does to the banner. */
sealed interface BannerAction {
    data class Show(val banner: ConnectivityBanner) : BannerAction
    data object Clear : BannerAction
    data object Keep : BannerAction
}

/**
 * The banner rules as a pure function (CONN-06): *Offline* on entering a problem, *Restored* only when leaving it for ONLINE. While
 * the problem lasts nothing is raised again, so a banner the user closed stays closed.
 */
object ConnectivityBannerPolicy {

    fun isProblem(state: NetworkState): Boolean = state == NetworkState.OFFLINE || state == NetworkState.SERVER_UNREACHABLE

    fun onStateChange(wasProblem: Boolean, state: NetworkState): BannerAction = when {
        !wasProblem && isProblem(state) -> BannerAction.Show(ConnectivityBanner.Offline)
        wasProblem && state == NetworkState.ONLINE -> BannerAction.Show(ConnectivityBanner.Restored)
        // Nobody knows whether the connection is back, so claim neither.
        wasProblem && state == NetworkState.UNKNOWN -> BannerAction.Clear
        else -> BannerAction.Keep
    }
}
