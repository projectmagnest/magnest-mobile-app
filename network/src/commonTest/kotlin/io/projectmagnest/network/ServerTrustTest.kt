package io.projectmagnest.network

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.engine.mock.respondRedirect
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import io.projectmagnest.network.server.HttpNotAllowedException
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerNotProvenException
import io.projectmagnest.network.support.FakeServerGate
import io.projectmagnest.network.support.FakeServerProvider
import io.projectmagnest.network.support.NetworkTestEnv
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** MOB-CONN-2 and 6 in every client: plain HTTP only at home, and the token only after the proof. */
@OptIn(ExperimentalCoroutinesApi::class)
class ServerTrustTest {

    private var tokenReads = 0

    private val token = object : ServerHeader {
        override val name = HttpHeaders.Authorization
        override suspend fun value(server: Server) = "Bearer secret".also { tokenReads++ }
    }

    private val gate = FakeServerGate()

    private fun TestScope.env(
        server: Server = Server("http://192.168.1.20:8080/"),
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { respondOk("body") },
    ) = NetworkTestEnv(StandardTestDispatcher(testScheduler), FakeServerProvider(server), gate, setOf(token), handler = handler)

    @Test
    fun `without a proof nothing is sent and the token is not even read`() = runTest {
        gate.proven = false
        val env = env()

        val failure = env.api.call<Throwable?>(request = { endpoint("items") }, onFailure = { it }) { null }

        assertEquals(ServerNotProvenException::class, failure!!::class)
        assertFailsWith<ServerNotProvenException> { env.clients.create("images").get("http://192.168.1.20:8080/image") }
        assertEquals(0, tokenReads)
        assertEquals(0, env.requests.size)
    }

    @Test
    fun `with a proof the request carries the token and its body can be read afterwards`() = runTest {
        val env = env()

        val body = env.clients.create("images").get("http://192.168.1.20:8080/image").bodyAsText()

        assertEquals("body", body)
        assertEquals("Bearer secret", env.requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun `plain http to the internet is refused before anything is sent`() = runTest {
        val env = env()

        listOf(env.clients.create("images"), env.clients.createUntrusted("check")).forEach { client ->
            assertFailsWith<HttpNotAllowedException> { client.get("http://magnest.example.com/image") }
        }
        assertEquals(0, env.requests.size)
    }

    @Test
    fun `a redirect to plain http on the internet is not followed`() = runTest {
        val env = env { respondRedirect("http://magnest.example.com/image") }

        assertFailsWith<HttpNotAllowedException> { env.clients.create("images").get("http://192.168.1.20:8080/image") }
        assertEquals(1, env.requests.size)
    }

    @Test
    fun `a redirect to another host does not carry the token`() = runTest {
        val env = env { if (it.url.host == "192.168.1.20") respondRedirect("http://192.168.1.99/image") else respondOk() }

        env.clients.create("images").get("http://192.168.1.20:8080/image")

        assertEquals(listOf("Bearer secret", null), env.requests.map { it.headers[HttpHeaders.Authorization] })
    }

    @Test
    fun `the client for a server that is not trusted yet asks without token and proof and follows no redirect`() = runTest {
        gate.proven = false
        val env = env { respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "http://192.168.1.99/")) }

        val response = env.clients.createUntrusted("check").get("http://192.168.1.20:8080/info")

        assertEquals(302, response.status.value)
        assertNull(env.requests.single().headers[HttpHeaders.Authorization])
        assertEquals(0, tokenReads)
    }

    @Test
    fun `a request without an answer is reported and other errors are not`() = runTest {
        val server = Server("http://192.168.1.20:8080/")
        val answers = ArrayDeque<MockRequestHandleScope.() -> HttpResponseData>()
        val env = env(server) { answers.removeFirst()() }
        val client = env.clients.create("images")
        suspend fun get() = runCatching { client.get("http://192.168.1.20:8080/image") }

        answers += { throw IOException("refused") }
        answers += { respond("", HttpStatusCode.BadGateway) }
        repeat(2) { get() }
        assertEquals(listOf(server, server), gate.withoutAnswer)

        answers += { respond("", HttpStatusCode.InternalServerError) }
        get()
        gate.proven = false
        get()
        assertEquals(2, gate.withoutAnswer.size)
    }
}
