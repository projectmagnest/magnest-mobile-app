package io.projectmagnest.connect.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.http.parseQueryString
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.network.server.AddressKind
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.CertificateProblem
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerCheck
import io.projectmagnest.server.ServerChecker
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager

@Inject
@ContributesBinding(AppScope::class)
class DefaultConnectInteractor internal constructor(
    private val checker: ServerChecker,
    private val manager: ServerManager,
    private val servers: ServerProvider,
    private val auth: AuthManager,
    private val attempts: SignInAttemptStore,
    private val returns: SignInReturns,
    private val tokens: TokenExchange,
    private val dispatchers: DispatcherProvider,
) : ConnectInteractor {

    /** A finished sign-in that waits for the user's answer. Only in memory: it holds the token. */
    private class Waiting(val address: ServerAddress, val grant: TokenGrant)

    private val logTag = logTag()
    private var waiting: Waiting? = null

    override val signInReturn: StateFlow<String?> = returns.pending

    override val connectedServer: Flow<ConnectedServer?> =
        combine(servers.current, manager.addresses, auth.authState) { server, addresses, session ->
            val inUse = addresses.firstOrNull { it.baseUrl == server?.baseUrl }
            if (inUse == null || session !is AuthState.Authenticated) {
                null
            } else {
                ConnectedServer(inUse.host, inUse.label, session.userName, onlyAtHome = addresses.all { it.kind == AddressKind.HOME })
            }
        }

    /** Away from home the first address may be one that does not work there. */
    private fun connectedAddress() = (manager.connection.value as? ServerConnection.Connected)?.address

    override suspend fun knownAddress(): String? {
        servers.awaitLoaded()
        // As the user would type it. With the scheme when another service may answer first: HTTPS is tried on its own port.
        return (connectedAddress() ?: manager.addresses.value.firstOrNull())?.let { address ->
            val hasPort = ':' in address.label.substringAfterLast(']')
            if (address.isHttps || hasPort) address.label else address.baseUrl.removeSuffix("/")
        }
    }

    override suspend fun startSignIn(typedAddress: String): StartResult = withContext(dispatchers.io) {
        when (val check = checker.check(typedAddress)) {
            is ServerCheck.Ready -> {
                val attempt = SignInAttempt.create(check.address.baseUrl, check.identityKey)
                attempts.write(attempt)
                StartResult.OpenPage(attempt.pageUrl())
            }
            is ServerCheck.BadCertificate -> StartResult.Refused(check.problem.toConnectProblem())
            is ServerCheck.HomeNetworkNotAllowed -> StartResult.NeedsHomeNetwork(check.address.label)
            ServerCheck.InvalidAddress -> StartResult.Refused(ConnectProblem.InvalidAddress)
            ServerCheck.NeedsHttps -> StartResult.Refused(ConnectProblem.NeedsHttps)
            ServerCheck.NoAnswer -> StartResult.Refused(ConnectProblem.NoAnswer)
            ServerCheck.NotMagnest -> StartResult.Refused(ConnectProblem.NotMagnest)
            ServerCheck.SetupNotFinished -> StartResult.Refused(ConnectProblem.SetupNotFinished)
            ServerCheck.TooOld -> StartResult.Refused(ConnectProblem.ServerTooOld)
            ServerCheck.UseHttpsAddress -> StartResult.Refused(ConnectProblem.UseHttpsAddress)
        }
    }

    override suspend fun finishSignIn(): FinishResult = withContext(dispatchers.io) {
        val query = returns.take()?.let { parseQueryString(it.substringAfter('?', "").substringBefore('#')) }
        val attempt = attempts.read()
        if (query == null || attempt == null || query["state"] != attempt.state) {
            // The running sign-in goes on: the right answer may still come.
            Reporter.warn("an answer that belongs to no running sign-in was dropped", where = logTag)
            return@withContext FinishResult.NotOurs
        }
        attempts.delete()
        val code = query["code"]
        when {
            query["error"] == "access_denied" -> FinishResult.Cancelled
            code.isNullOrEmpty() -> FinishResult.Failed
            else -> connect(attempt, code)
        }
    }

    private suspend fun connect(attempt: SignInAttempt, code: String): FinishResult {
        val address = ServerAddress.ofBaseUrl(attempt.baseUrl) ?: return FinishResult.Failed
        // Whoever has the code and the verifier gets the token, and the network may have changed while the browser was open.
        if (!provesAgain(address, attempt.identityKey)) return FinishResult.Failed
        val grant = tokens.exchange(attempt, code)?.takeIf { it.identityKey == attempt.identityKey } ?: return FinishResult.Failed
        if (isOtherUser(grant)) {
            waiting = Waiting(address, grant)
            return FinishResult.OtherUser
        }
        store(address, grant)
        return FinishResult.Connected
    }

    /** Only a session that ended by itself left something behind: signing out has deleted it (MOB-CONN-9). */
    private fun isOtherUser(grant: TokenGrant): Boolean {
        val ended = (auth.authState.value as? AuthState.Unauthenticated)?.takeIf { it.isEnded } ?: return false
        return ended.serverId == grant.identityKey && ended.userId != null && ended.userId != grant.userId
    }

    override suspend fun confirmOtherUser(): FinishResult {
        val (address, grant) = waiting?.let { it.address to it.grant } ?: return FinishResult.Failed
        waiting = null
        withContext(dispatchers.io) { store(address, grant) }
        return FinishResult.Connected
    }

    override fun declineOtherUser() {
        waiting = null
    }

    private suspend fun store(address: ServerAddress, grant: TokenGrant) = withContext(NonCancellable) {
        val previous = servers.current.value?.id
        // The session first, so that nobody sees the new server signed out.
        auth.signIn(address.toServer(grant.identityKey), grant.token, grant.userId, grant.userName)
        manager.connect(address, grant.identityKey)
        if (previous != null && previous != grant.identityKey) auth.forget(previous)
    }

    /** Coming back from the browser can wake the network up, so one failed try means little. The code lives for a minute. */
    private suspend fun provesAgain(address: ServerAddress, identityKey: String): Boolean {
        repeat(PROOF_ATTEMPTS) { attempt ->
            if (attempt > 0) delay(PROOF_RETRY_MILLIS)
            if (checker.proves(address, identityKey)) return true
        }
        return false
    }

    private fun CertificateProblem.toConnectProblem(): ConnectProblem = when (this) {
        CertificateProblem.NOT_TRUSTED -> ConnectProblem.CertificateNotTrusted
        CertificateProblem.EXPIRED -> ConnectProblem.CertificateExpired
        CertificateProblem.OTHER_NAME -> ConnectProblem.CertificateOtherName
    }

    private companion object {
        const val PROOF_ATTEMPTS = 3
        const val PROOF_RETRY_MILLIS = 1_000L
    }
}
