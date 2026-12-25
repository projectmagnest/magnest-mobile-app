package io.projectmagnest.network

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.http.ContentType
import io.ktor.client.request.accept
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.request as send
import io.ktor.client.statement.HttpResponse
import io.ktor.http.appendPathSegments
import io.ktor.http.takeFrom
import io.ktor.serialization.ContentConvertException
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.network.server.NoServerException
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.network.server.requireCurrent
import io.projectmagnest.network.server.whileCurrent

/**
 * The **business** client: every feature endpoint goes through it. It is the skeleton all services share (DATA-10 … DATA-13), so
 * each service writes only its request and its ladder:
 *
 * ```
 * override suspend fun item(id: String): ItemResult = api.call(
 *     request = { endpoint("v1", "items", id) },
 *     onFailure = { ItemResult.Transient(it) },
 * ) { r ->
 *     when (r.status.value) {
 *         HttpStatus.OK -> ItemResult.Success(r.decode<ItemDto>(api.json).toDomain())
 *         HttpStatus.UNAUTHORIZED -> ItemResult.SessionExpired
 *         HttpStatus.NOT_FOUND -> ItemResult.Unavailable
 *         else -> ItemResult.Transient(null)
 *     }
 * }
 * ```
 *
 * - **Main-safe**: request, body and classification run on the IO dispatcher (DATA-08).
 * - **Bound to one server.** The request goes to the server that was current when the call started. After a switch the call
 *   ends in `onFailure`, never in a classified answer of the old server (KMP-04).
 * - **Catches only** what a network can cause: no server, connection errors and timeouts, and a body that does not decode.
 *   Cancellation propagates, so leaving a screen cancels the request. Anything else is a bug and should crash.
 */
@Inject
@SingleIn(AppScope::class)
class ApiClient internal constructor(
    clients: ServerHttpClientFactory,
    observers: Set<ApiObserver>,
    private val servers: ServerProvider,
    private val dispatchers: DispatcherProvider,
    /** The app's one `Json`, here so that a service needs no second dependency to decode a body. */
    val json: Json,
) {

    private val http = clients.create(where = "Http-Api", logLevel = LogLevel.BODY, observers = observers) {
        install(ContentNegotiation) { json(json) }
        // Errors come as problem details, and an endpoint without another answer refuses a client that does not take them (406).
        defaultRequest { accept(ContentType.Application.ProblemJson) }
    }

    /**
     * Sends one request and classifies the response.
     *
     * @param request builds the request; the URL already holds the server's address, so add only the path, with
     *   [endpoint]. `GET` unless `method` is set.
     * @param classify maps status and body to the endpoint's result. Suspends, because it reads the body.
     */
    suspend fun <R> call(
        request: HttpRequestBuilder.() -> Unit,
        onFailure: (Throwable) -> R,
        classify: suspend (HttpResponse) -> R,
    ): R = exchange(onFailure) { server ->
        classify(
            send {
                url.takeFrom(server.baseUrl)
                attributes.put(ServerHttpClientFactory.ServerKey, server)
                request()
            },
        )
    }

    /**
     * The same guarantees for code that needs the [HttpClient] itself, such as a generated client. Build that client **inside**
     * [block], from the [Server] it receives: one that is kept outlives the server it was built for.
     */
    suspend fun <R> exchange(
        onFailure: (Throwable) -> R,
        block: suspend HttpClient.(Server) -> R,
    ): R {
        val server = servers.current.value ?: return onFailure(NoServerException())
        return try {
            val result = withContext(dispatchers.io) { servers.whileCurrent(server) { http.block(server) } }
            servers.requireCurrent(server)
            result
        } catch (e: CancellationException) {
            // Ktor may report a timeout as a cancellation. If the caller itself is alive, its cause is the real failure.
            currentCoroutineContext().ensureActive()
            onFailure(e.cause as? IOException ?: throw e)
        } catch (e: IOException) {
            onFailure(e)
        } catch (e: SerializationException) {
            onFailure(e)
        } catch (e: ContentConvertException) {
            onFailure(e)
        } catch (e: NoTransformationFoundException) {
            // Not our content type: typically the HTML page of a proxy or a hotel Wi-Fi login.
            onFailure(e)
        }
    }
}

/**
 * The path of the request below the server's base path, one argument per segment. Each is encoded as a whole, a `/` included,
 * so an id from the outside cannot turn the request into another one.
 */
fun HttpRequestBuilder.endpoint(vararg segments: String) {
    url.appendPathSegments(segments.asList(), encodeSlash = true)
}
