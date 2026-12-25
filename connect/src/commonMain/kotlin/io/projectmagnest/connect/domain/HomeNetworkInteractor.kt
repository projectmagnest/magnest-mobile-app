package io.projectmagnest.connect.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.projectmagnest.auth.store.SecureStore
import io.projectmagnest.server.HomeNetworkAccess

enum class HomeNetworkState { NotAsked, Refused, Allowed }

/** Access to the home network, which Android asks the user for (MOB-CONN-4). */
interface HomeNetworkInteractor {

    /** What holds right now: the user may have changed it in the phone's settings. */
    suspend fun state(): HomeNetworkState

    /** The user answered. The app asks only once, so from now on a missing permission reads as [HomeNetworkState.Refused]. */
    suspend fun onAnswered()
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultHomeNetworkInteractor internal constructor(
    private val access: HomeNetworkAccess,
    /** Not a secret, but it must not come back from a backup: a new installation has to ask again. */
    private val store: SecureStore,
) : HomeNetworkInteractor {

    override suspend fun state(): HomeNetworkState {
        access.refresh()
        return when {
            access.isAllowed.value -> HomeNetworkState.Allowed
            store.read(KEY) != null -> HomeNetworkState.Refused
            else -> HomeNetworkState.NotAsked
        }
    }

    override suspend fun onAnswered() = store.write(KEY, "asked")

    private companion object {
        const val KEY = "home-network"
    }
}
