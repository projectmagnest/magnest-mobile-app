package io.projectmagnest.network.server

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.network.di.NetworkScope

/**
 * Something that keeps data of the current server: a list in memory, an image cache, a database. Contribute it into the set and
 * [clear] is called when the app leaves the server the data came from (KMP-04).
 *
 * [clear] runs **after** the switch, so a cache that can be read at that moment also stores [Server.id] with its data and
 * compares it on every read. The signal then frees the space; the id is what keeps old data off the screen.
 */
interface ServerCache {
    suspend fun clear()
}

/** Watches [ServerProvider.current] from app start and clears every [ServerCache] when a server is left. */
@Inject
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class ServerCacheCleaner internal constructor(
    private val servers: ServerProvider,
    private val caches: Set<ServerCache>,
    @param:NetworkScope private val scope: CoroutineScope,
) : StartupTask {

    private val logTag = logTag()

    override fun start() {
        // Undispatched: the server in use at launch is noted before anything can switch it.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var left: String? = null
            servers.current.map { it?.id }.distinctUntilChanged().collect { id ->
                if (left != null) clearAll()
                left = id
            }
        }
    }

    private suspend fun clearAll() = caches.forEach { cache ->
        try {
            cache.clear()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // One broken cache must not keep the others full of another server's data.
            Reporter.error("a cache could not be cleared after a server switch", exception = e, where = logTag)
        }
    }
}
