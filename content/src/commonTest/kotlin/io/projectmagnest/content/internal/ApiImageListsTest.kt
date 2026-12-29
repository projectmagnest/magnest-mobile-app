package io.projectmagnest.content.internal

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
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ServerImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ApiImageListsTest {

    private val json = Json { ignoreUnknownKeys = true }
    private var url = ""

    private suspend fun page(cursor: String?, status: Int, body: String, grid: ImageGrid = ImageGrid.Library): ListPageResult<ServerImage> {
        val type = if (status < 400) "application/json" else "application/problem+json"
        val engine = MockEngine { request ->
            url = request.url.toString()
            respond(body, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, type))
        }
        val client = HttpClient(engine) { install(ContentNegotiation) { json(json) } }
        return client.page("http://nas/", grid, cursor, 50, json)
    }

    @Test
    fun `a page is read with its position`() = runTest {
        val body = """{"items":[
            {"id":"a","width":3,"height":4,"format":"jpeg","animated":false,"animatedPreview":false,"savedAt":"2026-12-25T10:00:00Z","title":"Hills"},
            {"id":"b","width":5,"height":6,"format":"gif","animated":true,"animatedPreview":true,"savedAt":"2026-12-24T10:00:00Z","title":" "}
        ],"nextCursor":"n"}"""

        val expected = listOf(
            ServerImage("a", 3, 4, Instant.parse("2026-12-25T10:00:00Z"), "Hills"),
            ServerImage("b", 5, 6, Instant.parse("2026-12-24T10:00:00Z"), animatedFormat = "GIF"),
        )
        assertEquals(ListPageResult.Loaded(expected, "n"), page("c", 200, body))
        assertEquals("http://nas/api/v1/library/items?limit=50&after=c", url)
    }

    @Test
    fun `refusals are told apart`() = runTest {
        val badCursor = """{"code":"paging.cursor-invalid"}"""

        assertEquals(ListPageResult.CursorExpired, page("c", 400, badCursor))
        assertEquals(ListPageResult.Failed(ListFailure.Unavailable), page(null, 400, badCursor))
        assertEquals(ListPageResult.Failed(ListFailure.SessionExpired), page("c", 401, """{"code":"auth.token-invalid"}"""))
        assertEquals(ListPageResult.Failed(ListFailure.NotAllowed), page(null, 403, """{"code":"auth.scope-missing"}"""))
        assertEquals(ListPageResult.Failed(ListFailure.Unavailable), page("c", 503, ""))
    }

    /** MOB-LIB-5 and 6. */
    @Test
    fun `every grid has its own list`() = runTest {
        val empty = """{"items":[]}"""

        assertEquals(ListPageResult.Loaded(emptyList(), null), page(null, 200, empty, ImageGrid.Unsorted))
        assertEquals("http://nas/api/v1/library/unsorted/items?limit=50", url)
        page("c", 200, empty, ImageGrid.Collection("a1"))
        assertEquals("http://nas/api/v1/collections/a1/items?limit=50&after=c", url)
    }

    @Test
    fun `a collection that does not exist is told apart from an address that does not`() = runTest {
        val collection = ImageGrid.Collection("a1")

        assertEquals(ListPageResult.Failed(ListFailure.Gone), page(null, 404, """{"code":"content.collection-not-found"}""", collection))
        assertEquals(ListPageResult.Failed(ListFailure.Unavailable), page(null, 404, "", collection))
    }

    /** MOB-LIB-14. */
    @Test
    fun `a section and what is in none of them are grids of their own`() = runTest {
        val empty = """{"items":[]}"""

        page(null, 200, empty, ImageGrid.Section("c", "s"))
        assertEquals("http://nas/api/v1/collections/c/sections/s/items?limit=50", url)
        page(null, 200, empty, ImageGrid.OutsideSections("c"))
        assertEquals("http://nas/api/v1/collections/c/items?outsideSections=true&limit=50", url)
        val gone = page(null, 404, """{"code":"content.section-not-found"}""", ImageGrid.Section("c", "s"))
        assertEquals(ListPageResult.Failed(ListFailure.SectionGone), gone)
    }
}
