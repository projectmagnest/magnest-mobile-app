package io.projectmagnest.apiclient

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import io.projectmagnest.apiclient.apis.LibraryApi
import io.projectmagnest.apiclient.models.Collection
import io.projectmagnest.apiclient.models.ImageFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Pins what the app relies on in the generated code, so a new generator or description cannot change it unnoticed. */
class GeneratedClientTest {

    private val engine = MockEngine { respond(PAGE, headers = headersOf(HttpHeaders.ContentType, "application/json")) }
    private val http = HttpClient(engine) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }

    @Test
    fun `paths go below the address with its base path and only given parameters are sent`() = runTest {
        LibraryApi("https://home.example.test/magnest/", http).listLibrary(limit = 50)

        assertEquals("https://home.example.test/magnest/api/v1/library/items?limit=50", engine.requestHistory.single().url.toString())
    }

    @Test
    fun `values and fields from a newer server do not break the list`() = runTest {
        val page = LibraryApi("https://home.example.test/", http).listLibrary().body()

        assertEquals(ImageFormat.UNKNOWN_DEFAULT_OPEN_API, page.items.single().format)
        assertNull(page.nextCursor)
    }

    @Test
    fun `a collection of a server with API 1_4_0 can be read`() {
        val collection = Json.decodeFromString<Collection>(
            """{"id":"c","name":"Mountains","imageCount":3,"newestImages":[],"createdAt":"2026-12-25T10:00:00Z"}""",
        )

        assertNull(collection.hidden)
        assertNull(collection.sectionCount)
        assertNull(collection.imagesOutsideSections)
    }

    private companion object {
        const val PAGE = """{"items":[{"id":"0198c0de-0000-7000-8000-000000000001","width":3,"height":4,"format":"from-the-future",
            "animated":false,"animatedPreview":false,"savedAt":"2026-12-25T10:00:00Z","fieldFromTheFuture":1}]}"""
    }
}
