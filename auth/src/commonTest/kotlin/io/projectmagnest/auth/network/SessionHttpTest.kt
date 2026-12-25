package io.projectmagnest.auth.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.AuthState.Reason
import io.projectmagnest.auth.support.HOME
import io.projectmagnest.auth.support.WORK
import io.projectmagnest.network.server.Server
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SessionHttpTest {

    private class FakeTokens(private val tokens: Map<Server, String>) : SessionTokens {
        val rejected = mutableListOf<Triple<Server, String, TokenRejection>>()
        override suspend fun tokenFor(server: Server) = tokens[server]
        override suspend fun onTokenRejected(server: Server, token: String, rejection: TokenRejection) {
            rejected += Triple(server, token, rejection)
        }
    }

    private val tokens = FakeTokens(mapOf(HOME to "live"))
    private val observer = RejectedTokenObserver(tokens, MagnestTokenVerdict(Json { ignoreUnknownKeys = true }))

    private suspend fun answer(status: Int, body: String, authorization: String? = "Bearer sent"): HttpResponse =
        HttpClient(MockEngine { respond(body, HttpStatusCode.fromValue(status)) }).get("https://home.example.test/items") {
            authorization?.let { header(HttpHeaders.Authorization, it) }
        }

    private fun error(code: String) = """{"type":"about:blank","title":"t","status":401,"code":"$code"}"""

    @Test
    fun `the bearer header carries the server's token or nothing`() = runTest {
        val header = BearerHeader(tokens)

        assertEquals("Bearer live", header.value(HOME))
        assertNull(header.value(WORK))
    }

    @Test
    fun `a definitive refusal reports the token the request carried`() = runTest {
        observer.onErrorResponse(HOME, answer(401, error("auth.token-invalid")))

        assertEquals(Triple(HOME, "sent", TokenRejection(Reason.SESSION_REVOKED)), tokens.rejected.single())
    }

    @Test
    fun `anything less than definitive keeps the session`() = runTest {
        val answers = listOf(
            answer(401, "<html>Sign in to the hotel Wi-Fi</html>"),
            answer(401, ""),
            answer(401, error("auth.code-from-the-future")),
            answer(403, error("auth.scope-missing")),
            answer(500, error("auth.token-invalid")),
            answer(401, error("auth.token-invalid"), authorization = null),
        )

        answers.forEach { observer.onErrorResponse(HOME, it) }

        assertEquals(emptyList(), tokens.rejected)
    }
}
