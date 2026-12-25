package io.projectmagnest.library.domain.network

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
import io.projectmagnest.apiclient.apis.LibraryApi
import io.projectmagnest.library.domain.LibraryImage
import io.projectmagnest.library.domain.LibraryPageResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class LibraryServiceTest {

    private val json = Json { ignoreUnknownKeys = true }
    private var url = ""

    private suspend fun page(cursor: String?, status: Int, body: String): LibraryPageResult {
        val type = if (status < 400) "application/json" else "application/problem+json"
        val engine = MockEngine { request ->
            url = request.url.toString()
            respond(body, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, type))
        }
        val client = HttpClient(engine) { install(ContentNegotiation) { json(json) } }
        return LibraryApi("http://nas/", client).page(cursor, 50, json)
    }

    @Test
    fun `a page is read with its position`() = runTest {
        val body = """{"items":[
            {"id":"a","width":3,"height":4,"format":"jpeg","animated":false,"animatedPreview":false,"savedAt":"2026-12-25T10:00:00Z","title":"Hills"},
            {"id":"b","width":5,"height":6,"format":"gif","animated":true,"animatedPreview":true,"savedAt":"2026-12-24T10:00:00Z","title":" "}
        ],"nextCursor":"n"}"""

        val expected = listOf(
            LibraryImage("a", 3, 4, Instant.parse("2026-12-25T10:00:00Z"), "Hills"),
            LibraryImage("b", 5, 6, Instant.parse("2026-12-24T10:00:00Z"), animatedFormat = "GIF"),
        )
        assertEquals(LibraryPageResult.Loaded(expected, "n"), page("c", 200, body))
        assertEquals("http://nas/api/v1/library/items?limit=50&after=c", url)
    }

    @Test
    fun `refusals are told apart`() = runTest {
        val badCursor = """{"code":"paging.cursor-invalid"}"""

        assertEquals(LibraryPageResult.CursorExpired, page("c", 400, badCursor))
        assertEquals(LibraryPageResult.Unavailable, page(null, 400, badCursor))
        assertEquals(LibraryPageResult.SessionExpired, page("c", 401, """{"code":"auth.token-invalid"}"""))
        assertEquals(LibraryPageResult.Unavailable, page(null, 403, """{"code":"auth.scope-missing"}"""))
        assertEquals(LibraryPageResult.Unavailable, page("c", 503, ""))
    }
}
