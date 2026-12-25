package io.projectmagnest.settings.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import io.ktor.http.Url
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.network.server.ServerProvider

/** @param server the host of the address in use. */
data class Account(val server: String, val userName: String?)

/** The only thing the settings ViewModel talks to. */
interface SettingsInteractor {

    /** `null` while nobody is signed in. */
    val account: Flow<Account?>

    /** Ends the access on the server too. The server's addresses stay. */
    suspend fun signOut()
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultSettingsInteractor internal constructor(private val auth: AuthManager, servers: ServerProvider) : SettingsInteractor {

    override val account: Flow<Account?> = combine(auth.authState, servers.current) { session, server ->
        if (session is AuthState.Authenticated && server != null) Account(Url(server.baseUrl).host, session.userName) else null
    }

    override suspend fun signOut() = auth.signOut()
}
