package io.projectmagnest.server.support

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import io.projectmagnest.auth.store.SecureStore
import io.projectmagnest.connectivity.ConnectivityMonitor
import io.projectmagnest.connectivity.LinkStatus
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import io.projectmagnest.network.HttpConnections
import io.projectmagnest.server.CertificateProblem
import io.projectmagnest.server.HomeNetworkAccess
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.internal.CertificateProblems
import io.projectmagnest.server.internal.DefaultServerManager
import io.projectmagnest.server.internal.DefaultServerVersion
import io.projectmagnest.server.internal.HomeNetworkGuard
import io.projectmagnest.server.internal.NameLookup
import io.projectmagnest.server.internal.ServerProbe
import io.projectmagnest.server.internal.ServerStore
import io.projectmagnest.server.internal.SignatureVerifier
import kotlin.io.encoding.Base64

private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

/** Identity keys as the server writes them. */
val MY_KEY = base64.encode("my-server".encodeToByteArray())
val OTHER_KEY = base64.encode("other-server".encodeToByteArray())

fun address(baseUrl: String): ServerAddress = requireNotNull(ServerAddress.ofBaseUrl(baseUrl)) { baseUrl }

/** "Signs" by repeating key and message, so only the holder of the right key gives the right answer. */
object FakeSignatures : SignatureVerifier {
    fun sign(key: String, message: String) = base64.encode((base64.decode(key).decodeToString() + message).encodeToByteArray())
    override fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray) =
        signature.contentEquals(publicKey + message)
}

class CertificateException(val problem: CertificateProblem) : IOException("certificate")

object FakeCertificates : CertificateProblems {
    override fun of(failure: Throwable) = (failure as? CertificateException)?.problem
}

/** What answers at one address. */
sealed interface Host {
    data object Silent : Host
    data object Refuses : Host
    data class BadCertificate(val problem: CertificateProblem) : Host
    data class Page(val body: String = "<html>router</html>", val status: Int = 200) : Host
    data class Magnest(
        val key: String = MY_KEY,
        val apiVersion: String = "1.4.0",
        val setupOpen: Boolean = false,
        val httpsRequired: Boolean = false,
        val shownKey: String? = key,
    ) : Host
}

/** The network: what answers where. Every address not listed refuses the connection. */
class FakeNetwork(private val dispatcher: CoroutineDispatcher) {
    val hosts = mutableMapOf<String, Host>()
    val asked = mutableListOf<String>()

    private val engine = MockEngine.create {
        dispatcher = this@FakeNetwork.dispatcher
        addHandler { answer(it) }
    }

    internal val probe =
        ServerProbe(HttpClient(engine) { install(ContentNegotiation) { json(TestJson) } }, FakeSignatures, FakeCertificates)

    private suspend fun MockRequestHandleScope.answer(request: HttpRequestData): HttpResponseData {
        val base = request.url.let { "${it.protocol.name}://${it.host}:${it.port}" }
        asked += base
        return when (val host = hosts[base] ?: Host.Refuses) {
            Host.Silent -> awaitCancellation()
            Host.Refuses -> throw IOException("refused")
            is Host.BadCertificate -> throw CertificateException(host.problem)
            is Host.Page -> respond(host.body, HttpStatusCode.fromValue(host.status), headersOf(HttpHeaders.ContentType, "text/html"))
            is Host.Magnest -> respond(host.answer(request), headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }
    }

    private suspend fun Host.Magnest.answer(request: HttpRequestData): String =
        if (request.url.encodedPath.endsWith("/identity-proof")) {
            val nonce = TestJson.parseToJsonElement(
                request.body.toByteArray().decodeToString(),
            ).jsonObject.getValue("nonce").jsonPrimitive.content
            """{"publicKey":"$key","signature":"${FakeSignatures.sign(key, "magnest-identity-v1\n$nonce")}"}"""
        } else {
            val identity = shownKey?.let { ""","identity":{"algorithm":"ed25519","publicKey":"$it"}""" }.orEmpty()
            """{"apiVersion":"$apiVersion","serverVersion":"0.1.0","installationType":"home",
                "setupOpen":$setupOpen,"httpsRequired":$httpsRequired$identity}"""
        }
}

/** The phone's answer about the home network, and which name leads where. */
class FakeHomeNetwork(allowed: Boolean = true) :
    HomeNetworkAccess,
    NameLookup {
    override val isAllowed = MutableStateFlow(allowed)
    val ips = mutableMapOf<String, List<String>>()
    val lookedUp = mutableListOf<String>()

    var refreshes = 0
    override fun refresh() {
        refreshes++
    }
    override suspend fun ipsOf(host: String): List<String> {
        lookedUp += host
        return ips[host].orEmpty()
    }

    internal val guard = HomeNetworkGuard(this, this)
}

val TestJson = Json { ignoreUnknownKeys = true }

class InMemorySecureStore : SecureStore {
    val entries = mutableMapOf<String, String>()
    override suspend fun read(key: String) = entries[key]
    override suspend fun write(key: String, value: String) {
        entries[key] = value
    }
    override suspend fun delete(key: String) {
        entries.remove(key)
    }
}

/** One start of the app. Pass the same [disk] to a second one to restart it. */
class ServerTestEnv(scope: CoroutineScope, dispatcher: CoroutineDispatcher, val disk: InMemorySecureStore = InMemorySecureStore()) {
    val network = FakeNetwork(dispatcher)
    val link = MutableStateFlow(LinkStatus(connected = true, fingerprint = "home"))
    val homeNetwork = FakeHomeNetwork()
    val isForeground = MutableStateFlow(true)
    var drops = 0

    private val watch = object : AppForegroundWatch {
        override val isForeground = this@ServerTestEnv.isForeground
    }

    val manager = DefaultServerManager(
        store = ServerStore(disk, TestJson),
        monitor = object : ConnectivityMonitor {
            override val linkStatus = link
        },
        connections = object : HttpConnections {
            override suspend fun dropAll() {
                drops++
            }
        },
        probe = { network.probe },
        homeNetwork = homeNetwork.guard,
        foreground = watch,
        scope = scope,
    ).also { it.start() }

    val version = DefaultServerVersion(disk, TestJson, manager, manager, { network.probe }, watch, scope).also { it.start() }
}
