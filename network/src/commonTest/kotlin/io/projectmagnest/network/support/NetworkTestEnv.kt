package io.projectmagnest.network.support

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.libcommon.build.AppBuild
import io.projectmagnest.network.ApiClient
import io.projectmagnest.network.ApiObserver
import io.projectmagnest.network.ServerHeader
import io.projectmagnest.network.ServerHttpClientFactory
import io.projectmagnest.network.di.NetworkBindings
import io.projectmagnest.network.log.HttpLogPolicy
import io.projectmagnest.network.log.HttpLogSettingsRepository
import io.projectmagnest.network.log.HttpLogSettingsStore
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerCache
import io.projectmagnest.network.server.ServerGate
import io.projectmagnest.network.server.ServerNotProvenException
import io.projectmagnest.network.server.ServerProvider

/** A server the test switches by hand. */
class FakeServerProvider(server: Server? = Server("https://api.example.test/")) : ServerProvider {
    override val current = MutableStateFlow(server)
}

/** Lets everything pass, or nothing. Records whether anybody asked. */
class FakeServerGate(var proven: Boolean = true) : ServerGate {
    override suspend fun <T> whileProven(server: Server, block: suspend () -> T): T =
        if (proven) block() else throw ServerNotProvenException()

    val withoutAnswer = mutableListOf<Server>()
    override fun onNoAnswer(server: Server) {
        withoutAnswer += server
    }
}

/** The production clients over a scripted engine: everything but the socket is real. */
class NetworkTestEnv(
    private val dispatcher: CoroutineDispatcher,
    val servers: FakeServerProvider = FakeServerProvider(),
    val gate: FakeServerGate = FakeServerGate(),
    headers: Set<ServerHeader> = emptySet(),
    observers: Set<ApiObserver> = emptySet(),
    isDebug: Boolean = false,
    handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
) {
    private val mockEngine = MockEngine.create {
        this.dispatcher = this@NetworkTestEnv.dispatcher
        addHandler(handler)
    } as MockEngine

    val requests: List<HttpRequestData> get() = mockEngine.requestHistory

    /** The production `Json`, so tests decode exactly as the app does. */
    val json = object : NetworkBindings {
        override val serverHeaders = emptySet<ServerHeader>()
        override val apiObservers = emptySet<ApiObserver>()
        override val serverCaches = emptySet<ServerCache>()
    }.provideJson()

    private val build = AppBuild(isDebug)

    val clients = ServerHttpClientFactory(
        engine = mockEngine as HttpClientEngine,
        headers = headers,
        servers = servers,
        gate = gate,
        logSettings = HttpLogSettingsRepository(InMemoryLogSettings, build, CoroutineScope(dispatcher)),
        build = build,
    )

    val api = ApiClient(clients, observers, servers, TestDispatcherProvider(dispatcher), json)
}

private object InMemoryLogSettings : HttpLogSettingsStore {
    override suspend fun read() = HttpLogPolicy()
    override suspend fun write(policy: HttpLogPolicy) = Unit
}
