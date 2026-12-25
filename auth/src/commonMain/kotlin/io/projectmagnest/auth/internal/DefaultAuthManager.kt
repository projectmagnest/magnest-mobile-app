package io.projectmagnest.auth.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionRevoker
import io.projectmagnest.auth.di.AuthScope
import io.projectmagnest.auth.network.SessionTokens
import io.projectmagnest.auth.network.TokenRejection
import io.projectmagnest.auth.store.SessionStore
import io.projectmagnest.auth.store.StoredSession
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider

/**
 * The session of the current server.
 *
 * - [resolved] is the truth: which server's session is known, and its token. [authState] is what the outside may see of it. Both
 *   change only inside [mutex], and the store is written before they are, so a process death never leaves a session on screen
 *   that is not on disk.
 * - Changes run in `NonCancellable`: the request that discovered a dead token may be cancelled at any moment, and a session that is
 *   half ended (gone on screen, still on disk) would come back at the next launch.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<AuthManager>())
@ContributesBinding(AppScope::class, binding = binding<SessionTokens>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class DefaultAuthManager internal constructor(
    private val servers: ServerProvider,
    private val store: SessionStore,
    // A function: the revoker sends requests, and the HTTP client that sends them asks this class for the token.
    private val revokers: () -> Set<SessionRevoker>,
    @param:AuthScope private val scope: CoroutineScope,
) : AuthManager,
    SessionTokens,
    StartupTask {

    /** @param token `null` while signed out. */
    private class Resolved(val serverId: String?, val token: String?)

    private val logTag = logTag()
    private val mutex = Mutex()

    /** `null` while the current server's session is being read. */
    private val resolved = MutableStateFlow<Resolved?>(null)

    /** The token that is being signed out, so its refusal by the server is not reported as a session that ended by itself. */
    private val signingOut = MutableStateFlow<String?>(null)

    private val mAuthState = MutableStateFlow<AuthState>(AuthState.Initializing)
    override val authState: StateFlow<AuthState> = mAuthState.asStateFlow()

    override fun start() {
        scope.launch {
            servers.awaitLoaded()
            servers.current.map { it?.id }.distinctUntilChanged().collect(::load)
        }
    }

    /** Ready when the stored session is read, not when the server confirmed it: launch must work offline (AUTH-04). */
    override suspend fun awaitReady() {
        resolved.filterNotNull().first()
    }

    private suspend fun load(serverId: String?) = mutex.withLock {
        // A sign-in for this server may have been faster.
        if (resolved.value?.let { it.serverId == serverId } == true) return@withLock
        resolved.value = null
        mAuthState.value = AuthState.Initializing
        publish(serverId, serverId?.let { store.read(it) })
    }

    override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) {
        require(token.isNotBlank()) { "a session needs a token" }
        change {
            val session = StoredSession(token = token, userId = userId, userName = userName)
            store.write(server.id, session)
            // Otherwise the switch to that server will find it.
            if (servers.current.value?.id == server.id) publish(server.id, session)
        }
    }

    override suspend fun signOut() {
        val current = resolved.value ?: return
        val serverId = current.serverId ?: return
        signingOut.value = current.token
        try {
            if (current.token != null) revoke()
        } finally {
            change {
                // The user may have signed in again while the revocation was retried: that session stays.
                if (resolved.value.let { it?.serverId == serverId && it.token == current.token }) {
                    store.delete(serverId)
                    publish(serverId, session = null, whenEmpty = AuthState.Reason.SIGNED_OUT)
                }
                signingOut.value = null
            }
        }
    }

    override suspend fun forget(serverId: String) = change {
        store.delete(serverId)
        if (resolved.value?.serverId == serverId) publish(serverId, session = null, whenEmpty = AuthState.Reason.SIGNED_OUT)
    }

    override suspend fun tokenFor(server: Server): String? {
        val known = resolved.value?.takeIf { it.serverId == server.id }
            // Being read right now: at launch, or just after a switch. A request for a server that is no longer the current one
            // must not wait: nothing will read that session again.
            ?: combine(resolved, servers.current) { session, current -> session to current }
                .first { (session, current) -> session?.serverId == server.id || current?.id != server.id }
                .first?.takeIf { it.serverId == server.id }
        return known?.token
    }

    override suspend fun onTokenRejected(server: Server, token: String, rejection: TokenRejection) {
        if (token == signingOut.value) return
        change {
            val current = resolved.value
            if (current?.serverId != server.id || current.token != token) {
                Reporter.debug("a rejected token is not the live one; the session stays", where = logTag)
                return@change
            }
            val userId = (mAuthState.value as? AuthState.Authenticated)?.userId
            val ended = StoredSession(userId = userId, endedAs = rejection.reason, endReason = rejection.endReason)
            store.write(server.id, ended)
            publish(server.id, ended)
        }
    }

    private suspend fun revoke() {
        val revoker = revokers().singleOrNull() ?: return
        val done = withTimeoutOrNull(REVOKE_TIMEOUT_MILLIS) {
            repeat(REVOKE_ATTEMPTS) { attempt ->
                if (revoker.revoke()) return@withTimeoutOrNull true
                delay(REVOKE_RETRY_MILLIS * (attempt + 1))
            }
            false
        }
        if (done != true) Reporter.warn("the server was not told about the sign-out; the token is wiped here", where = logTag)
    }

    private suspend fun change(block: suspend () -> Unit) = withContext(NonCancellable) { mutex.withLock { block() } }

    private fun publish(serverId: String?, session: StoredSession?, whenEmpty: AuthState.Reason = AuthState.Reason.NO_SESSION) {
        val state = when {
            serverId != null && session?.token != null -> AuthState.Authenticated(serverId, session.userId, session.userName)
            session?.endedAs != null -> AuthState.Unauthenticated(serverId, session.endedAs, session.endReason, session.userId)
            else -> AuthState.Unauthenticated(serverId, whenEmpty)
        }
        Reporter.debug("session: ${state::class.simpleName}", where = logTag)
        // The state first: whoever sees the token is allowed to see the session it belongs to.
        mAuthState.value = state
        resolved.value = Resolved(serverId, session?.token)
    }

    private companion object {
        const val REVOKE_ATTEMPTS = 3
        const val REVOKE_RETRY_MILLIS = 500L
        const val REVOKE_TIMEOUT_MILLIS = 5_000L
    }
}
