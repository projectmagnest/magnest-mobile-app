package io.projectmagnest.connect.domain

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import io.projectmagnest.coretesting.recordReports
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class KtorTokenExchangeTest {

    private val attempt = SignInAttempt("http://nas:8080/", "key", verifier = "the-verifier", state = "state")
    private val requests = mutableListOf<Pair<String, String>>()

    private fun exchange(status: Int, body: String, type: String = "application/json") = KtorTokenExchange(
        HttpClient(
            MockEngine { request ->
                requests += request.url.toString() to request.body.toByteArray().decodeToString()
                respond(body, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, type))
            },
        ) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } },
    )

    @Test
    fun `the code is exchanged with the verifier and the grant is read`() = runTest {
        val grant = assertNotNull(exchange(201, GRANT).exchange(attempt, "the-code"))

        assertEquals(listOf("mgn_secret", "u1", "Alex", "key"), listOf(grant.token, grant.userId, grant.userName, grant.identityKey))
        val (url, body) = requests.single()
        assertEquals("http://nas:8080/api/v1/auth/token", url)
        assertEquals(
            mapOf(
                "grantType" to "authorization_code",
                "code" to "the-code",
                "redirectUri" to "io.projectmagnest.android:/connected",
                "clientId" to "magnest-android",
                "codeVerifier" to "the-verifier",
            ),
            Json.parseToJsonElement(body).jsonObject.mapValues { it.value.jsonPrimitive.content },
        )
    }

    @Test
    fun `a refusal and an unusable answer give nothing and never log the token`() = runTest {
        val reports = recordReports {
            assertNull(exchange(400, """{"status":400,"code":"auth.code-invalid"}""").exchange(attempt, "c"))
            assertNull(exchange(200, "<html>", type = "text/html").exchange(attempt, "c"))
            assertNull(exchange(201, """{"accessToken":"mgn_secret"}""").exchange(attempt, "c"))
        }

        assertFalse("mgn_secret" in reports.toString(), reports.toString())
    }

    @Test
    fun `a lost connection gives nothing`() = runTest {
        val http = HttpClient(MockEngine { throw IOException("gone") }) { install(ContentNegotiation) { json() } }

        assertNull(KtorTokenExchange(http).exchange(attempt, "c"))
    }

    private companion object {
        const val GRANT = """{"accessToken":"mgn_secret","tokenType":"Bearer","scopes":["library:read"],"deviceId":"d1",
            "user":{"userId":"u1","username":"alex","displayName":"Alex"},
            "serverIdentity":{"algorithm":"ed25519","publicKey":"key"},"apiVersion":"1.4.0"}"""
    }
}
