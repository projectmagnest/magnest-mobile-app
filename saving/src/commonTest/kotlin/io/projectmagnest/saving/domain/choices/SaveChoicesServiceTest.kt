package io.projectmagnest.saving.domain.choices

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
import kotlinx.serialization.json.Json
import io.projectmagnest.apiclient.apis.CollectionsApi
import io.projectmagnest.apiclient.apis.ImagesApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SaveChoicesServiceTest {

    private val json = Json { ignoreUnknownKeys = true }
    private var request = ""

    private fun client(status: Int, body: String): HttpClient {
        val type = if (status < 400) "application/json" else "application/problem+json"
        val engine = MockEngine { call ->
            request = "${call.method.value} ${call.url} ${call.body.toByteArray().decodeToString()}".trim()
            respond(body, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, type))
        }
        return HttpClient(engine) { install(ContentNegotiation) { json(json) } }
    }

    @Test
    fun `the names keep the server's order`() = runTest {
        val names = CollectionsApi(
            "http://nas/",
            client(200, """[{"id":"s","name":"Night skies"},{"id":"m","name":"Mountains"}]"""),
        ).names()

        assertEquals(listOf(SaveCollection("s", "Night skies"), SaveCollection("m", "Mountains")), names)
        assertEquals("GET http://nas/api/v1/collection-names", request)
    }

    @Test
    fun `the rules are read`() = runTest {
        val body = """{"limits":{"maxFileSize":36700160,"maxPixels":100000000},"compression":{"maxSide":1280,"quality":90},
            "originalsAllowed":false,"lastSaveMode":"original","diskSpace":{"state":"ok"}}"""

        assertEquals(
            SaveRules(36_700_160, 100_000_000, 1280, 90, originalsAllowed = false),
            ImagesApi("http://nas/", client(200, body)).rules(),
        )
        assertEquals("GET http://nas/api/v1/images/save-options", request)
    }

    @Test
    fun `a refusal is no answer`() = runTest {
        assertNull(CollectionsApi("http://nas/", client(403, """{"code":"auth.scope-missing"}""")).names())
        assertNull(ImagesApi("http://nas/", client(503, "")).rules())
    }

    @Test
    fun `problems with a name are told apart`() = runTest {
        suspend fun create(
            status: Int,
            code: String,
        ) = CollectionsApi("http://nas/", client(status, """{"code":"$code"}""")).create("x", json)

        assertEquals(NewCollectionResult.Refused(NameProblem.TAKEN), create(409, "content.collection-name-taken"))
        assertEquals(NewCollectionResult.Refused(NameProblem.RESERVED), create(422, "content.collection-name-reserved"))
        assertEquals(NewCollectionResult.Refused(NameProblem.TOO_LONG), create(422, "content.collection-name-invalid"))
        assertEquals(NewCollectionResult.Unavailable, create(500, "server.error"))
    }

    @Test
    fun `the phone knows the simple rules for names itself`() {
        assertEquals(NameProblem.EMPTY, CollectionName.problemOf("  "))
        assertEquals(NameProblem.RESERVED, CollectionName.problemOf(" unSorted "))
        assertEquals(NameProblem.RESERVED, CollectionName.problemOf("Magpie"))
        assertEquals(NameProblem.TOO_LONG, CollectionName.problemOf("x".repeat(101)))
        assertNull(CollectionName.problemOf("  " + "x".repeat(100) + " "))
    }
}
