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
import io.ktor.http.takeFrom
import io.ktor.util.AttributeKey
import kotlinx.io.IOException
import io.projectmagnest.libcommon.build.AppBuild
import io.projectmagnest.network.log.HttpLogSettingsRepository
import io.projectmagnest.network.log.installReporterLogging
import io.projectmagnest.network.server.HttpNotAllowedException
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerGate
import io.projectmagnest.network.server.ServerNotProvenException
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.network.server.requireAllowed

/**
 * Creates the app's HTTP clients: one per concern (ADR-0008), all with the same rules. Every client
 * - runs on the platform's one engine, so they share its connections;
 * - refuses plain HTTP to an address that needs HTTPS, on every hop ([HttpNotAllowedException]);
 * - sends nothing to the current server before it proved its identity ([ServerGate]);
 * - attaches the contributed [ServerHeader]s to requests for the current server's origin and to nothing else;
 * - logs through the `Reporter` in debug builds only, below everything else, so the log shows what was really sent (NET-05).
 */
@Inject
@SingleIn(AppScope::class)
class ServerHttpClientFactory internal constructor(
    private val engine: HttpClientEngine,
    private val headers: Set<ServerHeader>,
    private val servers: ServerProvider,
    private val gate: ServerGate,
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
        val client = httpClient(where, logLevel, configure)
        // HttpSend runs once per hop and below the redirect handling, so the origin is checked for every address a request
        // really goes to. Ktor itself drops only `Authorization` on a redirect; a cookie or tenant header would travel on.
        client.plugin(HttpSend).intercept { request ->
            val url = request.url.build()
            requireAllowed(url)
            val server = request.attributes.getOrNull(ServerKey) ?: servers.current.value
            val call = if (server?.isOriginOf(url) == true) {
                // The credentials are read inside: before the proof they are not even in the request.
                try {
                    gate.whileProven(server) {
                        attachServerHeaders(request, server)
                        execute(request)
                    }.also { if (it.response.status.value in HttpStatus.NO_ANSWER_BEHIND_PROXY) gate.onNoAnswer(server) }
                } catch (e: IOException) {
                    if (e !is ServerNotProvenException) gate.onNoAnswer(server)
                    throw e
                }
            } else {
                attachServerHeaders(request, target = null)
                execute(request)
            }
            if (server == null || observers.isEmpty() || call.response.status.value < HttpStatus.BAD_REQUEST) {
                call
            } else {
                // A response body is a stream that can be read once. In memory, the observers and the service both read it.
                call.save().also { saved -> observers.forEach { it.onErrorResponse(server, saved.response) } }
            }
        }
        return client
    }

    /**
     * A client for talking to a server **before** it is trusted: is it there, is it Magnest, is it the right one. It never carries a
     * [ServerHeader], waits for no proof and follows no redirect, so what answers is what was asked. The rule about plain HTTP holds
     * here too.
     */
    fun createUntrusted(
        where: String,
        logLevel: LogLevel = LogLevel.INFO,
        configure: HttpClientConfig<*>.() -> Unit = {},
    ): HttpClient {
        val client = httpClient(where, logLevel) {
            followRedirects = false
            configure()
        }
        client.plugin(HttpSend).intercept { request ->
            requireAllowed(request.url.build())
            attachServerHeaders(request, target = null)
            execute(request)
        }
        return client
    }

    private fun httpClient(where: String, logLevel: LogLevel, configure: HttpClientConfig<*>.() -> Unit) = HttpClient(engine) {
        expectSuccess = false // a status is something to classify, not an exception (DATA-10)
        install(HttpTimeout) {
            connectTimeoutMillis = TIMEOUT_MILLIS
            // Silence on the connection, not the whole request: a large upload may take minutes.
            socketTimeoutMillis = TIMEOUT_MILLIS
        }
        if (build.isDebug) installReporterLogging(where, logLevel, logSettings)
        configure()
    }

    private suspend fun attachServerHeaders(request: HttpRequestBuilder, target: Server?) {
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

/**
 * Sends the request to [server] and to no other one: when the app has moved to another server or address meanwhile, the request fails
 * before anything is sent. For a client of its own; [ApiClient] does this by itself.
 */
fun HttpRequestBuilder.sendTo(server: Server) {
    url.takeFrom(server.baseUrl)
    attributes.put(ServerHttpClientFactory.ServerKey, server)
}
