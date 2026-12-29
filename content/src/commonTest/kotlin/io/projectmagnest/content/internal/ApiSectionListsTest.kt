package io.projectmagnest.content.internal

import io.projectmagnest.apiclient.apis.SectionsApi
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.Section
import io.projectmagnest.content.SectionResult
import io.projectmagnest.content.SectionsResult
import kotlin.test.Test
import kotlin.test.assertEquals

/** CORE-SEC-1 on the phone. */
class ApiSectionListsTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val urls = mutableListOf<String>()

    private fun dto(id: Int) = """{"id":"$id","collectionId":"c","name":"Section $id","imageCount":$id,"createdAt":"2026-12-25T10:00:00Z",
        "newestImage":{"id":"i$id","width":3,"height":4,"format":"jpeg","animated":false,"animatedPreview":false,"savedAt":"2026-12-25T10:00:00Z"}}"""

    private fun section(id: Int) = Section("$id", "c", "Section $id", id.toLong(), "i$id")

    private fun page(ids: IntRange, next: String?) =
        200 to """{"items":[${ids.joinToString(transform = ::dto)}]${next?.let { ""","nextCursor":"$it"""" }.orEmpty()}}"""

    private fun client(vararg answers: Pair<Int, String>): HttpClient {
        val left = answers.toMutableList()
        val engine = MockEngine { request ->
            urls += request.url.toString().substringAfter("/v1/")
            val (status, body) = left.removeAt(0)
            val type = if (status < 400) "application/json" else "application/problem+json"
            respond(body, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, type))
        }
        return HttpClient(engine) { install(ContentNegotiation) { json(json) } }
    }

    @Test
    fun `two hundred sections are read in the server's order`() = runTest {
        val result = client(page(1..100, "n"), page(100..200, null)).sections("http://nas/", "c", json)

        assertEquals(SectionsResult.Loaded((1..200).map(::section)), result)
        assertEquals(listOf("collections/c/sections?limit=100", "collections/c/sections?limit=100&after=n"), urls)
    }

    @Test
    fun `a position that is too old starts again once`() = runTest {
        val old = 400 to """{"code":"paging.cursor-invalid"}"""

        assertEquals(
            SectionsResult.Loaded(listOf(section(1))),
            client(page(2..3, "n"), old, page(1..1, null)).sections("http://nas/", "c", json),
        )
        val never = client(page(2..3, "n"), old, page(2..3, "n"), old).sections("http://nas/", "c", json)
        assertEquals(SectionsResult.Failed(ListFailure.Unavailable), never)
    }

    @Test
    fun `half a list is a failure`() = runTest {
        assertEquals(
            SectionsResult.Failed(ListFailure.Unavailable),
            client(page(1..100, "n"), 503 to "").sections("http://nas/", "c", json),
        )
        val gone = 404 to """{"code":"content.collection-not-found"}"""
        assertEquals(SectionsResult.Failed(ListFailure.Gone), client(gone).sections("http://nas/", "c", json))
    }

    @Test
    fun `one section may be gone while its collection is not`() = runTest {
        assertEquals(SectionResult.Loaded(section(4)), client(200 to dto(4)).section("http://nas/", "c", "4", json))
        val gone = 404 to """{"code":"content.section-not-found"}"""
        assertEquals(SectionResult.Failed(ListFailure.SectionGone), client(gone).section("http://nas/", "c", "4", json))
    }

    @Test
    fun `images are moved with one request and the answer is where they were`() = runTest {
        var body = ""
        val engine = MockEngine { request ->
            urls += request.url.toString().substringAfter("/v1/")
            body = request.body.toByteArray().decodeToString()
            val before = """{"items":[{"itemId":"a"},{"itemId":"b","sectionId":"p"}]}"""
            respond(before, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = HttpClient(engine) { install(ContentNegotiation) { json(json) } }
        val calls = SectionsApi("http://nas/", client)

        val answer = calls.moveToSections("c", placementsOf(mapOf("a" to "l", "b" to null)))
        assertEquals(mapOf("a" to null, "b" to "p"), answer.body().toPlaces())
        assertEquals(listOf("collections/c/item-sections"), urls)
        assertEquals("""{"items":[{"itemId":"a","sectionId":"l"},{"itemId":"b"}]}""", body)
    }
}
