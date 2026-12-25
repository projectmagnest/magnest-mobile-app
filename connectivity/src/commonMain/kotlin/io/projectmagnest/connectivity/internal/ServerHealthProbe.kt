package io.projectmagnest.connectivity.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.http.isSuccess
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import io.projectmagnest.connectivity.ConnectivityConfig
import io.projectmagnest.connectivity.di.ConnectivityEngine
import io.projectmagnest.network.server.Server

/** Asks one server whether it is there. */
interface ServerHealthProbe {
    suspend fun isReachable(server: Server): Boolean
}

/**
 * `GET <base URL><health path>` on a client of its own: no credentials, no logging, short timeout.
 *
 * Redirects are not followed: a captive portal answers every request with a redirect to its login page, which then answers 200.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class HttpServerHealthProbe internal constructor(
    @param:ConnectivityEngine private val engine: HttpClientEngine,
    private val config: ConnectivityConfig,
) : ServerHealthProbe {

    private val client by lazy {
        HttpClient(engine) {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = TIMEOUT_MILLIS
                connectTimeoutMillis = TIMEOUT_MILLIS
            }
        }
    }

    // Whatever the engine throws (each platform has its own types) means the same here: no answer from the server.
    @Suppress("TooGenericExceptionCaught")
    override suspend fun isReachable(server: Server): Boolean = try {
        // `execute` closes the response without reading a body that nobody needs.
        client.prepareGet(server.baseUrl + config.healthPath.trimStart('/')).execute { it.status.isSuccess() }
    } catch (_: Exception) {
        // Only our own cancellation is one; Ktor's timeout is a failed probe.
        currentCoroutineContext().ensureActive()
        false
    }

    private companion object {
        /** A health probe that takes longer is already an answer. */
        const val TIMEOUT_MILLIS = 5_000L
    }
}
