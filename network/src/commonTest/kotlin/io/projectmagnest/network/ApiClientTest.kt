package io.projectmagnest.network

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.engine.mock.respondRedirect
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.Json
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import io.projectmagnest.coretesting.recordReports
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.support.FakeServerProvider
import io.projectmagnest.network.support.NetworkTestEnv
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What every client does by itself: the address, who gets the credentials, who sees an error, and what is logged. */
class ApiClientTest {

    private class Header(override val name: String, private val value: (Server) -> String?) : ServerHeader {
        override suspend fun value(server: Server): String? = value.invoke(server)
    }

    /** Reads the whole body, as a session that looks for an error code does. */
    private class RecordingObserver : ApiObserver {
        private val json = Json { ignoreUnknownKeys = true }
        val seen = mutableListOf<String>()
        override suspend fun onErrorResponse(server: Server, response: HttpResponse) {
            seen += "${server.id} ${response.status.value} ${response.apiErrorCode(json)}"
        }
    }

    private val bearer = Header("Authorization") { "Bearer secret-of-${it.id}" }
    private val tenant = Header("X-Tenant") { "tenant-7" }

    private fun TestScope.dispatcher() = StandardTestDispatcher(testScheduler)

    private suspend fun NetworkTestEnv.getItem(id: String = "1"): Int =
        api.call(request = { endpoint("v1", "items", id) }, onFailure = { throw it }) { it.status.value }

    @Test
    fun `with no contributors the request goes out bare`() = runTest {
        val env = NetworkTestEnv(dispatcher()) { respond("", HttpStatusCode.Unauthorized) }

        assertEquals(401, env.getItem())
        assertNull(env.requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun `every request takes problem details besides JSON`() = runTest {
        val env = NetworkTestEnv(dispatcher()) { respond("") }

        env.getItem()

        val accepted = env.requests.single().headers.getAll("Accept").orEmpty().joinToString()
        assertTrue("application/problem+json" in accepted && "application/json" in accepted, accepted)
    }

    @Test
    fun `paths are appended to the base path and encoded`() = runTest {
        val env = NetworkTestEnv(dispatcher(), FakeServerProvider(Server("http://10.0.0.5:8080/base/"))) { respondOk() }

        env.getItem("a/b c")

        assertEquals("http://10.0.0.5:8080/base/v1/items/a%2Fb%20c", env.requests.single().url.toString())
    }

    @Test
    fun `server headers go to the current server`() = runTest {
        val env = NetworkTestEnv(dispatcher(), headers = setOf(bearer, tenant)) { respondOk() }

        env.getItem()

        val sent = env.requests.single().headers
        assertEquals("Bearer secret-of-https://api.example.test/", sent[HttpHeaders.Authorization])
        assertEquals("tenant-7", sent["X-Tenant"])
    }

    @Test
    fun `server headers never go to another host`() = runTest {
        val env = NetworkTestEnv(dispatcher(), headers = setOf(bearer, tenant)) { respondOk() }

        env.clients.create("Http-Test").get("https://cdn.example.test/a.jpg")

        val sent = env.requests.single().headers
        assertNull(sent[HttpHeaders.Authorization])
        assertNull(sent["X-Tenant"])
    }

    @Test
    fun `a redirect to another host loses every server header and one that stays keeps them`() = runTest {
        val env = NetworkTestEnv(dispatcher(), headers = setOf(bearer, tenant)) { request ->
            when (request.url.encodedPath) {
                "/v1/items/1" -> respondRedirect("https://api.example.test/moved")
                "/moved" -> respondRedirect("https://cdn.example.test/final")
                else -> respondOk()
            }
        }

        assertEquals(200, env.getItem())

        val tenants = env.requests.map { it.url.host to it.headers["X-Tenant"] }
        assertEquals(listOf("api.example.test" to "tenant-7", "api.example.test" to "tenant-7", "cdn.example.test" to null), tenants)
        assertNull(env.requests.last().headers[HttpHeaders.Authorization])
    }

    @Test
    fun `two contributions of one header fail at startup`() = runTest {
        assertFailsWith<IllegalStateException> {
            NetworkTestEnv(dispatcher(), headers = setOf(bearer, Header("authorization") { null })) { respondOk() }
        }
    }

    @Test
    fun `an observer reads an error body and the service still reads it afterwards`() = runTest {
        val observer = RecordingObserver()
        val env = NetworkTestEnv(dispatcher(), observers = setOf(observer)) {
            respond("""{"title":"t","status":403,"code":"FORBIDDEN"}""", HttpStatusCode.Forbidden)
        }

        val code = env.api.call(request = {}, onFailure = { throw it }) { it.apiErrorCode(env.json) }

        assertEquals("FORBIDDEN", code)
        assertEquals(listOf("https://api.example.test/ 403 FORBIDDEN"), observer.seen)
    }

    @Test
    fun `an observer is not told about a success`() = runTest {
        val observer = RecordingObserver()
        val env = NetworkTestEnv(dispatcher(), observers = setOf(observer)) { respondOk() }

        env.getItem()

        assertTrue(observer.seen.isEmpty())
    }

    @Test
    fun `a debug build logs the headers really sent with the secret masked`() = runTest {
        val env = NetworkTestEnv(dispatcher(), headers = setOf(bearer), isDebug = true) { respondOk() }

        val log = recordReports { reporter ->
            env.getItem()
            reporter.lines.joinToString("\n")
        }

        assertContains(log, "Authorization: Bearer secr…(masked)")
        assertFalse("secret-of" in log, log)
    }

    @Test
    fun `a release build logs no traffic`() = runTest {
        val env = NetworkTestEnv(dispatcher(), headers = setOf(bearer)) { respondOk() }

        val log = recordReports { reporter ->
            env.getItem()
            reporter.lines.joinToString("\n")
        }

        assertFalse("api.example.test" in log, log)
    }
}
