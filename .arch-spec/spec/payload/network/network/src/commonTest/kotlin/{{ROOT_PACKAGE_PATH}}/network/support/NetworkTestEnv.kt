package {{ROOT_PACKAGE}}.network.support

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import {{ROOT_PACKAGE}}.coretesting.TestDispatcherProvider
import {{ROOT_PACKAGE}}.libcommon.build.AppBuild
import {{ROOT_PACKAGE}}.network.ApiClient
import {{ROOT_PACKAGE}}.network.ApiObserver
import {{ROOT_PACKAGE}}.network.ServerHeader
import {{ROOT_PACKAGE}}.network.ServerHttpClientFactory
import {{ROOT_PACKAGE}}.network.di.NetworkBindings
import {{ROOT_PACKAGE}}.network.log.HttpLogPolicy
import {{ROOT_PACKAGE}}.network.log.HttpLogSettingsRepository
import {{ROOT_PACKAGE}}.network.log.HttpLogSettingsStore
import {{ROOT_PACKAGE}}.network.server.Server
import {{ROOT_PACKAGE}}.network.server.ServerCache
import {{ROOT_PACKAGE}}.network.server.ServerProvider

/** A server the test switches by hand. */
class FakeServerProvider(server: Server? = Server("https://api.example.test/")) : ServerProvider {
    override val current = MutableStateFlow(server)
}

/** The production clients over a scripted engine: everything but the socket is real. */
class NetworkTestEnv(
    private val dispatcher: CoroutineDispatcher,
    val servers: FakeServerProvider = FakeServerProvider(),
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
        logSettings = HttpLogSettingsRepository(InMemoryLogSettings, build, CoroutineScope(dispatcher)),
        build = build,
    )

    val api = ApiClient(clients, observers, servers, TestDispatcherProvider(dispatcher), json)
}

private object InMemoryLogSettings : HttpLogSettingsStore {
    override suspend fun read() = HttpLogPolicy()
    override suspend fun write(policy: HttpLogPolicy) = Unit
}
