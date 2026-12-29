package io.projectmagnest.content.internal

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodedPath
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.CollectionEntryResult
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** MOB-LIB-5: the server's order with Unsorted in front. */
class ApiCollectionListsTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val urls = mutableListOf<String>()

    private fun images(vararg ids: String) = ids.joinToString(",", "[", "]") {
        """{"id":"$it","width":3,"height":4,"format":"jpeg","animated":false,"animatedPreview":false,"savedAt":"2026-12-25T10:00:00Z"}"""
    }

    private val answers = mutableMapOf(
        "/api/v1/library/counts" to (200 to """{"images":9,"unsorted":7}"""),
        "/api/v1/library/unsorted/items" to (200 to """{"items":${images("u1", "u2")},"nextCursor":"x"}"""),
        "/api/v1/collections" to (
            200 to """{"items":[{"id":"c","name":"Hills","imageCount":6,"createdAt":"2026-12-25T10:00:00Z","description":" ",
            "newestImages":${images("1", "2", "3", "4", "5", "6")}}],"nextCursor":"n"}"""
            ),
    )

    private suspend fun page(cursor: String?) = client().collections("http://nas/", cursor, 100, json)

    private fun client(): HttpClient {
        val engine = MockEngine { request ->
            urls += request.url.toString()
            val (status, body) = answers.getValue(request.url.encodedPath)
            val type = if (status < 400) "application/json" else "application/problem+json"
            respond(body, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, type))
        }
        return HttpClient(engine) { install(ContentNegotiation) { json(json) } }
    }

    private val hills = CollectionEntry.Collection("c", "Hills", null, 6, listOf("1", "2", "3", "4"))

    @Test
    fun `the first page starts with Unsorted and later ones do not`() = runTest {
        val unsorted = CollectionEntry.Unsorted(7, listOf("u1", "u2"))

        assertEquals(ListPageResult.Loaded(listOf(unsorted, hills), "n"), page(null))
        urls.clear()
        assertEquals(ListPageResult.Loaded(listOf<CollectionEntry>(hills), "n"), page("n"))
        assertEquals(listOf("http://nas/api/v1/collections?limit=100&after=n"), urls)
    }

    /** MOB-LIB-14: also for a server that knows no sections, as in the other tests. */
    @Test
    fun `a collection says how many sections it has`() = runTest {
        answers["/api/v1/collections"] = answers.getValue("/api/v1/collections").let { (status, body) ->
            status to body.replace(""""name":"Hills",""", """"name":"Hills","sectionCount":9,"imagesOutsideSections":4,"hidden":true,""")
        }

        assertEquals(
            ListPageResult.Loaded(listOf<CollectionEntry>(hills.copy(sectionCount = 9, imagesOutsideSections = 4, isHidden = true)), "n"),
            page("n"),
        )
    }

    @Test
    fun `the first page is complete or fails`() = runTest {
        answers["/api/v1/library/counts"] = 503 to ""
        assertEquals(ListPageResult.Failed(ListFailure.Unavailable), page(null))

        answers["/api/v1/collections"] = 403 to """{"code":"auth.scope-missing"}"""
        assertEquals(ListPageResult.Failed(ListFailure.NotAllowed), page(null))
    }

    @Test
    fun `an old position starts the list again`() = runTest {
        answers["/api/v1/collections"] = 400 to """{"code":"paging.cursor-invalid"}"""

        assertEquals(ListPageResult.CursorExpired, page("old"))
    }

    /** MOB-LIB-6. */
    @Test
    fun `one collection is read with its description and may be gone`() = runTest {
        answers["/api/v1/collections/c"] =
            200 to
            """{"id":"c","name":"Hills","imageCount":0,"createdAt":"2026-12-25T10:00:00Z","description":"Ridges","newestImages":[]}"""
        answers["/api/v1/collections/d"] = 404 to """{"code":"content.collection-not-found"}"""

        val hills = CollectionEntry.Collection("c", "Hills", "Ridges", 0, emptyList())
        assertEquals(CollectionEntryResult.Loaded(hills), client().collection("http://nas/", "c", json))
        assertEquals(CollectionEntryResult.Failed(ListFailure.Gone), client().collection("http://nas/", "d", json))
    }
}
