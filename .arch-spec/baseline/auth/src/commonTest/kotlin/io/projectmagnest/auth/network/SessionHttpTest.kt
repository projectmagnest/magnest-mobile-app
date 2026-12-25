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
import io.projectmagnest.auth.SessionEndReason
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
    private val observer = RejectedTokenObserver(tokens, ExampleTokenVerdict(Json { ignoreUnknownKeys = true }))

    private suspend fun answer(status: Int, body: String, authorization: String? = "Bearer sent"): HttpResponse =
        HttpClient(MockEngine { respond(body, HttpStatusCode.fromValue(status)) }).get("https://home.example.test/items") {
            authorization?.let { header(HttpHeaders.Authorization, it) }
        }

    private fun error(code: String, reason: String? = null) =
        """{"error":{"error":"$code","details":${reason?.let { """{"reason":"$it"}""" }}}}"""

    @Test
    fun `the bearer header carries the server's token or nothing`() = runTest {
        val header = BearerHeader(tokens)

        assertEquals("Bearer live", header.value(HOME))
        assertNull(header.value(WORK))
    }

    @Test
    fun `a definitive refusal reports the token the request carried`() = runTest {
        observer.onErrorResponse(HOME, answer(401, error("SESSION_REVOKED", reason = "new_login")))

        assertEquals(
            Triple(HOME, "sent", TokenRejection(Reason.SESSION_REVOKED, SessionEndReason.NEW_LOGIN)),
            tokens.rejected.single(),
        )
    }

    @Test
    fun `anything less than definitive keeps the session`() = runTest {
        val answers = listOf(
            answer(401, "<html>Sign in to the hotel Wi-Fi</html>"),
            answer(401, ""),
            answer(401, error("CODE_FROM_THE_FUTURE")),
            answer(403, error("SESSION_REVOKED")),
            answer(500, error("SESSION_REVOKED")),
            answer(401, error("SESSION_REVOKED"), authorization = null),
        )

        answers.forEach { observer.onErrorResponse(HOME, it) }

        assertEquals(emptyList(), tokens.rejected)
    }

    @Test
    fun `an unknown precise reason falls back to the coarse one`() = runTest {
        observer.onErrorResponse(HOME, answer(401, error("SESSION_EXPIRED", reason = "from_the_future")))

        assertEquals(TokenRejection(Reason.SESSION_EXPIRED, endReason = null), tokens.rejected.single().third)
    }
}
