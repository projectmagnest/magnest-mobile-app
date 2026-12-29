package io.projectmagnest.server.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.store.SecureStore
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.ApiVersion
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.server.ServerVersion
import io.projectmagnest.server.di.ServerScope

/**
 * Asks for the version every time the server has proved its identity, and when the app comes back to the front: a home server is updated
 * while the app is connected to it. Between two answers the last one holds, also without a connection and after a restart.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<ServerVersion>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class DefaultServerVersion internal constructor(
    private val store: SecureStore,
    private val json: Json,
    private val server: ServerManager,
    private val servers: ServerProvider,
    private val probe: () -> ServerProbe,
    private val foreground: AppForegroundWatch,
    @param:ServerScope private val scope: CoroutineScope,
) : ServerVersion,
    StartupTask {

    @Serializable
    private data class Entry(val identityKey: String, val apiVersion: String)

    private class Known(val version: ApiVersion?)

    private val mApi = MutableStateFlow<Known?>(null)
    override val api: Flow<ApiVersion?> = mApi.filterNotNull().map { it.version }.distinctUntilChanged()

    private var known: Entry? = null

    override fun start() {
        scope.launch {
            known = read()
            combine(server.connection, foreground.isForeground, ::Pair).collectLatest { (connection, isForeground) ->
                show(connection)
                if (connection is ServerConnection.Connected && isForeground) ask(connection)
            }
        }
    }

    private suspend fun show(connection: ServerConnection) {
        if (connection == ServerConnection.NoServer) {
            known = null
            store.delete(KEY)
        }
        if (connection == ServerConnection.Starting) return
        mApi.value = Known(known?.takeIf { it.identityKey == servers.current.value?.id }?.let { ApiVersion.parse(it.apiVersion) })
    }

    private suspend fun ask(connection: ServerConnection.Connected) {
        repeat(TRIES) { attempt ->
            if (attempt > 0) delay(PAUSE_MILLIS)
            val answer = withTimeoutOrNull(DefaultServerChecker.TIMEOUT_MILLIS) { probe().info(connection.address) }
            val info = (answer as? ProbeAnswer.Answer)?.value ?: return@repeat
            // The address has just proved who answers there. Another key means that this has changed; the next round will find out.
            if (info.identity?.publicKey != connection.server.id || ApiVersion.parse(info.apiVersion) == null) return
            val entry = Entry(connection.server.id, info.apiVersion)
            if (entry != known) {
                store.write(KEY, json.encodeToString(entry))
                known = entry
            }
            mApi.value = Known(ApiVersion.parse(entry.apiVersion))
            return
        }
    }

    private suspend fun read(): Entry? = store.read(KEY)?.let {
        try {
            json.decodeFromString<Entry>(it)
        } catch (_: SerializationException) {
            null
        }
    }

    internal companion object {
        const val KEY = "server-version"
        const val TRIES = 3
        const val PAUSE_MILLIS = 5_000L
    }
}
