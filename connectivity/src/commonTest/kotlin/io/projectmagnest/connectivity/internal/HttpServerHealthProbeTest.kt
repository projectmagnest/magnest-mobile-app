package io.projectmagnest.connectivity.internal

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import io.projectmagnest.connectivity.ConnectivityConfig
import io.projectmagnest.network.server.Server

class HttpServerHealthProbeTest {

    private val server = Server("https://api.example.test/base/")
    private val requests = mutableListOf<HttpRequestData>()

    private fun TestScope.probe(
        healthPath: String = "health",
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): HttpServerHealthProbe {
        val engine = MockEngine.create {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler { request ->
                requests += request
                handler(request)
            }
        }
        return HttpServerHealthProbe(engine, ConnectivityConfig(healthPath))
    }

    @Test
    fun `a 2xx is reachable and the path is relative to the base url`() = runTest {
        assertTrue(probe { respond("ok") }.isReachable(server))

        assertEquals("https://api.example.test/base/health", requests.single().url.toString())
        assertNull(requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun `a leading slash in the health path does not escape the base path`() = runTest {
        probe("/v1/health") { respond("ok") }.isReachable(server)

        assertEquals("https://api.example.test/base/v1/health", requests.single().url.toString())
    }

    @Test
    fun `an error status and a failed connection are not reachable`() = runTest {
        assertFalse(probe { respond("", HttpStatusCode.ServiceUnavailable) }.isReachable(server))
        assertFalse(probe { throw IOException("refused") }.isReachable(server))
    }

    @Test
    fun `the login page of a captive portal is not the server`() = runTest {
        val probe = probe { request ->
            if (request.url.host == "login.example.test") {
                respond("<html>log in</html>")
            } else {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://login.example.test/"))
            }
        }

        assertFalse(probe.isReachable(server))
        assertEquals(1, requests.size)
    }

    @Test
    fun `a server that does not answer in time is not reachable`() = runTest {
        assertFalse(probe { awaitCancellation() }.isReachable(server))
    }

    @Test
    fun `cancelling the caller is not an answer`() = runTest {
        val sent = CompletableDeferred<Unit>()
        val probe = probe {
            sent.complete(Unit)
            awaitCancellation()
        }
        var answer: Boolean? = null
        val job = launch { answer = probe.isReachable(server) }
        sent.await()

        job.cancelAndJoin()

        assertNull(answer)
    }
}
