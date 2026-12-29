package io.projectmagnest.network.di

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.network.HttpConnections
import java.io.IOException
import java.net.Socket
import java.util.Collections
import java.util.WeakHashMap

/**
 * Keeps hold of what OkHttp otherwise hides, so that connections can be dropped.
 *
 * Cancelling the calls and emptying the pool is not enough: the pool gives up only idle connections, and an HTTP/2 connection outlives
 * its cancelled calls. So the sockets are closed too; OkHttp never uses a closed one again.
 */
internal class OkHttpConnections(private val dispatchers: DispatcherProvider) : HttpConnections {

    private val dispatcher = Dispatcher()
    private val pool = ConnectionPool()
    private val sockets: MutableSet<Socket> = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    fun createEngine(): HttpClientEngine = OkHttp.create {
        // Here and not as a preconfigured client: Ktor builds one client per timeout setting, and this runs for each of them.
        config {
            dispatcher(this@OkHttpConnections.dispatcher)
            connectionPool(pool)
            // OkHttp sends a request again when a kept connection breaks, also when the server already has it. For a change that hides
            // a lost answer: the second answer says "nothing to do" or "name taken". Whoever sent the change finds out what happened.
            addInterceptor { chain ->
                val isRead = chain.request().method in READS
                (if (isRead) chain else chain.withRetryOnConnectionFailure(false)).proceed(chain.request())
            }
            addNetworkInterceptor { chain ->
                chain.connection()?.let { sockets += it.socket() }
                chain.proceed(chain.request())
            }
        }
    }

    private companion object {
        val READS = setOf("GET", "HEAD")
    }

    override suspend fun dropAll() = withContext(dispatchers.io) {
        dispatcher.cancelAll()
        val open = synchronized(sockets) { sockets.toList().also { sockets.clear() } }
        open.forEach { socket ->
            try {
                socket.close()
            } catch (_: IOException) {
                // It was already broken, which is just as good.
            }
        }
        pool.evictAll()
    }
}
