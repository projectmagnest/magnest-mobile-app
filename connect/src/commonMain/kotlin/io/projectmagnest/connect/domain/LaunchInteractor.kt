package io.projectmagnest.connect.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.http.Url
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.libcommon.startup.StartupReadiness
import io.projectmagnest.network.server.ServerProvider

sealed interface LaunchStatus {
    /** What is stored is still being read. */
    data object Unknown : LaunchStatus

    /** The user has to connect first. */
    data object GettingReady : LaunchStatus

    /** @param host a server has no name of its own. */
    data class Connecting(val host: String) : LaunchStatus
}

enum class LaunchDestination { Content, Connect }

/** What the app does while the splash is shown (MOB-CONN-12). */
interface LaunchInteractor {
    val status: Flow<LaunchStatus>

    /** Returns when what is stored on the phone is read. Never waits for the server. */
    suspend fun awaitReady()

    /** Where the user belongs now. */
    suspend fun destination(): LaunchDestination
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultLaunchInteractor internal constructor(
    servers: ServerProvider,
    private val auth: AuthManager,
    private val returns: SignInReturns,
    private val attempts: SignInAttemptStore,
    private val readiness: StartupReadiness,
) : LaunchInteractor {

    override val status: Flow<LaunchStatus> = combine(servers.current, auth.authState) { server, session ->
        when {
            session.needsConnecting() -> LaunchStatus.GettingReady
            session == AuthState.Initializing || server == null -> LaunchStatus.Unknown
            else -> LaunchStatus.Connecting(Url(server.baseUrl).host)
        }
    }

    override suspend fun awaitReady() = readiness.await()

    override suspend fun destination(): LaunchDestination = when {
        auth.authState.value.needsConnecting() -> LaunchDestination.Connect
        // The browser came back with an answer after Android had ended the app. Only the connect screen takes it.
        auth.authState.value is AuthState.Unauthenticated && isSignInRunning() -> LaunchDestination.Connect
        else -> LaunchDestination.Content
    }

    /** Any app can send an answer, so without a sign-in of ours it means nothing. */
    private suspend fun isSignInRunning() = returns.pending.value != null && attempts.read() != null

    /** A session that ended by itself leaves its library: that is content (MOB-CONN-9). */
    private fun AuthState.needsConnecting() = this is AuthState.Unauthenticated && !isEnded
}
