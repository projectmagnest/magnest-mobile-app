package io.projectmagnest.network

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.save
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.plugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.util.AttributeKey
import io.projectmagnest.libcommon.build.AppBuild
import io.projectmagnest.network.log.HttpLogSettingsRepository
import io.projectmagnest.network.log.installReporterLogging
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider

/**
 * Creates the app's HTTP clients: one per concern (ADR-0008), all with the same rules. Every client
 * - runs on the platform's one engine, so they share its connections;
 * - attaches the contributed [ServerHeader]s to requests for the current server's origin and to nothing else;
 * - logs through the `Reporter` in debug builds only, below everything else, so the log shows what was really sent (NET-05).
 */
@Inject
@SingleIn(AppScope::class)
class ServerHttpClientFactory internal constructor(
    private val engine: HttpClientEngine,
    private val headers: Set<ServerHeader>,
    private val servers: ServerProvider,
    private val logSettings: HttpLogSettingsRepository,
    private val build: AppBuild,
) {

    init {
        val repeated = headers.groupBy { it.name.lowercase() }.filterValues { it.size > 1 }.keys
        check(repeated.isEmpty()) { "more than one ServerHeader is bound for $repeated; bind exactly one per name" }
    }

    /**
     * @param where the log tag of this client.
     * @param logLevel what debug builds log. Use [LogLevel.HEADERS] for a client that moves images or files.
     * @param observers told about error responses, see [ApiObserver].
     */
    fun create(
        where: String,
        logLevel: LogLevel = LogLevel.HEADERS,
        observers: Set<ApiObserver> = emptySet(),
        configure: HttpClientConfig<*>.() -> Unit = {},
    ): HttpClient {
        val client = HttpClient(engine) {
            expectSuccess = false // a status is something to classify, not an exception (DATA-10)
            install(HttpTimeout) {
                connectTimeoutMillis = TIMEOUT_MILLIS
                // Silence on the connection, not the whole request: a large upload may take minutes.
                socketTimeoutMillis = TIMEOUT_MILLIS
            }
            if (build.isDebug) installReporterLogging(where, logLevel, logSettings)
            configure()
        }
        // HttpSend runs once per hop and below the redirect handling, so the origin is checked for every address a request
        // really goes to. Ktor itself drops only `Authorization` on a redirect; a cookie or tenant header would travel on.
        client.plugin(HttpSend).intercept { request ->
            val server = request.attributes.getOrNull(ServerKey) ?: servers.current.value
            attachServerHeaders(request, server)
            val call = execute(request)
            if (server == null || observers.isEmpty() || call.response.status.value < HttpStatus.BAD_REQUEST) {
                call
            } else {
                // A response body is a stream that can be read once. In memory, the observers and the service both read it.
                call.save().also { saved -> observers.forEach { it.onErrorResponse(server, saved.response) } }
            }
        }
        return client
    }

    private suspend fun attachServerHeaders(request: HttpRequestBuilder, server: Server?) {
        val target = server?.takeIf { it.isOriginOf(request.url.build()) }
        headers.forEach { header ->
            request.headers.remove(header.name)
            target?.let { header.value(it) }?.let { request.headers.append(header.name, it) }
        }
    }

    internal companion object {
        /** The server a request was created for. Without it the current one is taken when the request is sent. */
        val ServerKey = AttributeKey<Server>("Server")

        private const val TIMEOUT_MILLIS = 20_000L
    }
}
