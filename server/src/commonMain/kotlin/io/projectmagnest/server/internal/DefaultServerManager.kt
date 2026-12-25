package io.projectmagnest.server.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import io.projectmagnest.connectivity.ConnectivityMonitor
import io.projectmagnest.connectivity.LinkStatus
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.network.HttpConnections
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerGate
import io.projectmagnest.network.server.ServerNotProvenException
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.AddressAttempt
import io.projectmagnest.server.AddressFailure
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.server.di.ServerScope

/**
 * Picks the address to use and holds the proof that the right server answers there.
 *
 * Every trigger (the network changed, the home network was allowed, the addresses changed, [tryAgain]) goes through one `collectLatest`, so a newer one cancels the
 * round that is running. A round starts by ending the old proof, and only then drops the old connections and tries the addresses: from
 * the first moment on, no request passes the [ServerGate].
 *
 * `Server.id` is the server's identity key. So all addresses of a server share one session and one image cache, and moving between them
 * is not a switch of the server.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<ServerManager>())
@ContributesBinding(AppScope::class, binding = binding<ServerProvider>())
@ContributesBinding(AppScope::class, binding = binding<ServerGate>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class DefaultServerManager internal constructor(
    private val store: ServerStore,
    private val monitor: ConnectivityMonitor,
    private val connections: HttpConnections,
    // A function: the probe's HTTP client comes from the factory that asks this class for the server.
    private val probe: () -> ServerProbe,
    private val homeNetwork: HomeNetworkGuard,
    @param:ServerScope private val scope: CoroutineScope,
) : ServerManager,
    ServerProvider,
    ServerGate,
    StartupTask {

    private val logTag = logTag()
    private val mutex = Mutex()
    private var stored: StoredServer? = null

    private val mConnection = MutableStateFlow<ServerConnection>(ServerConnection.Starting)
    override val connection: StateFlow<ServerConnection> = mConnection.asStateFlow()

    private val mAddresses = MutableStateFlow<List<ServerAddress>>(emptyList())
    override val addresses: StateFlow<List<ServerAddress>> = mAddresses.asStateFlow()

    /** While no address answers, the server keeps the address it had last: the session belongs to the server, not to the connection. */
    private val mCurrent = MutableStateFlow<Server?>(null)
    override val current: StateFlow<Server?> = mCurrent.asStateFlow()

    /** Counts what asks for a new round. A state, not a stream: a burst collapses into one round. */
    private val rounds = MutableStateFlow(0)

    override fun start() {
        scope.launch {
            mutex.withLock { publish(store.read()) }
            combine(monitor.linkStatus, homeNetwork.isAllowed, rounds) { link, _, _ -> link }.collectLatest(::findAddress)
        }
    }

    override suspend fun awaitLoaded() {
        connection.first { it != ServerConnection.Starting }
    }

    override fun tryAgain() = rounds.update { it + 1 }

    override suspend fun connect(address: ServerAddress, identityKey: String) = change {
        val known = stored?.takeIf { it.identityKey == identityKey }?.addresses.orEmpty()
        StoredServer(identityKey, if (address in known) known else known + address).also { store.write(it) }
    }

    override suspend fun forget() = change {
        store.delete()
        null
    }

    private suspend fun change(block: suspend () -> StoredServer?) = withContext(NonCancellable) {
        awaitLoaded()
        mutex.withLock { publish(block()) }
        tryAgain()
    }

    private fun publish(server: StoredServer?) {
        // The proof first: it must not outlive the server or the address it is about.
        mConnection.value = if (server == null) ServerConnection.NoServer else ServerConnection.Checking
        stored = server
        mAddresses.value = server?.addresses.orEmpty()
        mCurrent.value = server?.let { new ->
            val inUse = mCurrent.value?.takeIf { it.id == new.identityKey && new.addresses.any { a -> a.baseUrl == it.baseUrl } }
            inUse ?: new.addresses.first().toServer(new.identityKey)
        }
    }

    private suspend fun findAddress(link: LinkStatus) {
        val server = mutex.withLock {
            stored.also { if (it != null) mConnection.value = ServerConnection.Checking }
        } ?: return
        connections.dropAll()
        if (!link.connected) {
            // Between two networks there is a moment without any: not worth a message.
            delay(LINK_LOSS_SETTLE_MILLIS)
            finish(server, ServerConnection.Unreachable(offline = true, attempts = emptyList()))
            return
        }
        val attempts = mutableListOf<AddressAttempt>()
        for (address in server.addresses) {
            val failure = tryAddress(address, server.identityKey)
            if (failure == null) {
                finish(server, ServerConnection.Connected(address, address.toServer(server.identityKey)))
                return
            }
            attempts += AddressAttempt(address, failure)
        }
        finish(server, ServerConnection.Unreachable(offline = false, attempts))
    }

    /** `null` when the server proved its identity there. An address without an answer in time is skipped. */
    private suspend fun tryAddress(address: ServerAddress, identityKey: String): AddressFailure? {
        var failure: AddressFailure? = AddressFailure.NoAnswer
        withTimeoutOrNull(ADDRESS_TIMEOUT_MILLIS) {
            failure =
                if (homeNetwork.blocks(address)) AddressFailure.HomeNetworkNotAllowed else probe().proves(address, identityKey).failure()
        }
        return failure
    }

    private fun ProbeAnswer<Boolean>.failure(): AddressFailure? = when (this) {
        ProbeAnswer.NoAnswer -> AddressFailure.NoAnswer
        ProbeAnswer.NotMagnest -> AddressFailure.OtherServer
        is ProbeAnswer.BadCertificate -> AddressFailure.BadCertificate(problem)
        is ProbeAnswer.Answer -> if (value) null else AddressFailure.OtherServer
    }

    private suspend fun finish(server: StoredServer, result: ServerConnection) = mutex.withLock {
        // The server was changed meanwhile: its own round follows.
        if (stored !== server) return@withLock
        Reporter.debug("connection: ${result::class.simpleName}", where = logTag)
        // The address first: whoever sees "connected" may send a request at once.
        if (result is ServerConnection.Connected) mCurrent.value = result.server
        mConnection.value = result
    }

    override suspend fun <T> whileProven(server: Server, block: suspend () -> T): T {
        val proof = withTimeoutOrNull(MAX_WAIT_MILLIS) {
            connection.first { it != ServerConnection.Starting && it != ServerConnection.Checking }
        }
        if (proof !is ServerConnection.Connected || proof.server != server) throw ServerNotProvenException()
        return coroutineScope {
            // Fails this scope, and with it the request, as soon as the proof is no longer the one the request relies on.
            val watch = launch {
                connection.first { it !== proof }
                throw ServerNotProvenException()
            }
            block().also { watch.cancel() }
        }
    }

    internal companion object {
        const val ADDRESS_TIMEOUT_MILLIS = 2_000L
        const val LINK_LOSS_SETTLE_MILLIS = 500L

        /** Enough for a few addresses that do not answer; then the caller learns that the server is out of reach. */
        const val MAX_WAIT_MILLIS = 10_000L
    }
}
