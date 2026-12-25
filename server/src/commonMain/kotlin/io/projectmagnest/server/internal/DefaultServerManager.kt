package io.projectmagnest.server.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import io.projectmagnest.connectivity.ConnectivityMonitor
import io.projectmagnest.connectivity.LinkStatus
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.network.HttpConnections
import io.projectmagnest.network.server.AddressKind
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
 * Every trigger (the network changed, the app came back to the front, the home network was allowed, the addresses changed, a request got no
 * answer, [tryAgain]) goes through one `collectLatest`, so a newer one cancels the round that is running. A round starts by ending the old proof, and only then drops the old connections and tries the addresses: from
 * the first moment on, no request passes the [ServerGate].
 *
 * While no address works, it keeps trying as long as the app is in front of the user (MOB-CONN-8). That is quiet: the state changes only when
 * the result does.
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
    private val foreground: AppForegroundWatch,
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

    /** Of its own, because [connection] changes before [current] does: whoever waited must find both. */
    private val isLoaded = MutableStateFlow(false)

    /** Counts what asks for a new round. A state, not a stream: a burst collapses into one round. */
    private val rounds = MutableStateFlow(0)

    /** The latest server that gave no answer to a request. Many requests fail at once; one check is enough. */
    private val silences = Channel<Server>(Channel.CONFLATED)

    override fun start() {
        scope.launch { watchReturns() }
        scope.launch { for (server in silences) checkSilence(server) }
        scope.launch {
            mutex.withLock { publish(store.read()) }
            isLoaded.value = true
            combine(monitor.linkStatus, homeNetwork.isAllowed, rounds) { link, _, _ -> link }.collectLatest(::findAddress)
        }
    }

    override suspend fun awaitLoaded() {
        isLoaded.first { it }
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

    override suspend fun add(address: ServerAddress, identityKey: String): Boolean {
        var isOurs = false
        edit { server ->
            isOurs = server.identityKey == identityKey
            if (isOurs && address !in server.addresses) server.addresses + address else server.addresses
        }
        return isOurs
    }

    override suspend fun remove(address: ServerAddress) = edit { it.addresses - address }

    override suspend fun move(address: ServerAddress, by: Int) = edit { server ->
        val from = server.addresses.indexOf(address)
        if (from < 0) return@edit server.addresses
        val others = server.addresses - address
        val to = (from + by).coerceIn(0, others.size)
        others.take(to) + address + others.drop(to)
    }

    /** A new round only for a real change: it ends the proof, and with it the requests that are running. */
    private suspend fun edit(addresses: (StoredServer) -> List<ServerAddress>) = withContext(NonCancellable) {
        awaitLoaded()
        val hasChanged = mutex.withLock {
            val server = stored ?: return@withLock false
            val new = addresses(server)
            if (new.isEmpty() || new == server.addresses) return@withLock false
            publish(server.copy(addresses = new).also { store.write(it) })
            true
        }
        if (hasChanged) tryAgain()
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

    /**
     * The phone may have slept or changed networks unnoticed. The first time in front is the start, which has its own round. A server that
     * is connected is only asked: a new round would end the uploads that run (MOB-IMG-8).
     */
    private suspend fun watchReturns() {
        foreground.isForeground.dropWhile { !it }.drop(1).filter { it }.collect {
            homeNetwork.refresh()
            val proof = connection.value
            if (proof is ServerConnection.Connected) silences.trySend(proof.server) else tryAgain()
        }
    }

    override fun onNoAnswer(server: Server) {
        silences.trySend(server)
    }

    /** One request can fail by itself, so the proof ends only when the server does not answer this question either. */
    private suspend fun checkSilence(server: Server) {
        val proof = connection.value as? ServerConnection.Connected ?: return
        if (proof.server == server && tryAddress(proof.address, server.id) != null && connection.value === proof) tryAgain()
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
        var pause = FIRST_PAUSE_MILLIS
        while (true) {
            val result = tryAll(server, link)
            finish(server, result)
            if (result is ServerConnection.Connected) return
            delay(pause)
            foreground.isForeground.first { it }
            pause = (pause * 2).coerceAtMost(LONGEST_PAUSE_MILLIS)
        }
    }

    private suspend fun tryAll(server: StoredServer, link: LinkStatus): ServerConnection {
        val attempts = mutableListOf<AddressAttempt>()
        server.addresses.forEach { address ->
            val failure = tryAddress(address, server.identityKey)
                ?: return ServerConnection.Connected(address, address.toServer(server.identityKey), attempts)
            val needsTailscale = failure == AddressFailure.NoAnswer && address.kind == AddressKind.TAILSCALE
            attempts += AddressAttempt(address, if (needsTailscale && link.isTailscaleOff()) AddressFailure.TailscaleOff else failure)
        }
        return ServerConnection.Unreachable(offline = false, attempts)
    }

    /** Inside Tailscale the phone has one of its addresses. Another VPN is no Tailscale. */
    private fun LinkStatus.isTailscaleOff() =
        vpnAddresses?.none { AddressKind.of(it.substringBefore('%')) == AddressKind.TAILSCALE } == true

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

        /** Between two tries while nothing answers: a little longer each time. */
        const val FIRST_PAUSE_MILLIS = 3_000L
        const val LONGEST_PAUSE_MILLIS = 60_000L
        const val LINK_LOSS_SETTLE_MILLIS = 500L

        /** Enough for a few addresses that do not answer; then the caller learns that the server is out of reach. */
        const val MAX_WAIT_MILLIS = 10_000L
    }
}
