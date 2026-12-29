package io.projectmagnest.content.internal

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.TrashSummary
import io.projectmagnest.content.TrashedCollection
import io.projectmagnest.content.TrashedImageResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant

/** CORE-TRASH-2. */
class ApiTrashTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val urls = mutableListOf<String>()
    private val deletedAt = "2026-12-20T10:00:00Z"
    private val purgeAt = "2027-01-19T10:00:00Z"

    private fun image(id: String) =
        """{"id":"$id","width":3,"height":4,"format":"jpeg","animated":false,"animatedPreview":false,"savedAt":"2026-12-01T10:00:00Z"}"""

    private fun client(body: String, status: Int = 200): HttpClient {
        val engine = MockEngine { request ->
            urls += request.url.toString()
            val type = if (status < 400) "application/json" else "application/problem+json"
            respond(body, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, type))
        }
        return HttpClient(engine) { install(ContentNegotiation) { json(json) } }
    }

    @Test
    fun `the numbers and how long things are kept come from the server`() = runTest {
        assertEquals(TrashSummary(14, 3, 1), client("""{"days":14,"images":3,"collections":1}""").trashSummary("http://nas/"))
        assertEquals(null, client("", 503).trashSummary("http://nas/"))
    }

    @Test
    fun `images come in pages with their dates`() = runTest {
        val body = """{"items":[{"image":${image("a")},"deletedAt":"$deletedAt","purgeAt":"$purgeAt"}],"nextCursor":"n"}"""

        val page = assertIs<ListPageResult.Loaded<*>>(client(body).trashedImages("http://nas/", "c", 50, json))

        assertEquals("n", page.next)
        assertEquals(listOf("http://nas/api/v1/trash/items?limit=50&after=c"), urls)
        assertEquals(1, page.items.size)
    }

    @Test
    fun `collections show at most four images`() = runTest {
        val newest = (1..6).joinToString(",") { image("$it") }
        val body = """{"items":[{"id":"m","name":"Hills","imageCount":9,"newestImages":[$newest],"deletedAt":"$deletedAt",
            "purgeAt":"$purgeAt"}]}"""

        val page = assertIs<ListPageResult.Loaded<TrashedCollection>>(
            client(body).trashedCollections("http://nas/", null, 50, json),
        )

        assertEquals(listOf("1", "2", "3", "4"), page.items.single().newestImages)
        assertEquals(Instant.parse(purgeAt), page.items.single().purgeAt)
        assertEquals(null, page.next)
        assertEquals(false, page.items.single().isHidden)
        assertEquals(0, page.items.single().imagesTrashedWithIt)
    }

    /** CORE-HID-6. */
    @Test
    fun `a hidden collection says so and how many images went with it`() = runTest {
        val body = """{"items":[{"id":"m","name":"Memes","imageCount":2,"newestImages":[],"deletedAt":"$deletedAt",
            "purgeAt":"$purgeAt","hidden":true,"imagesTrashedWithIt":21}]}"""

        val page = assertIs<ListPageResult.Loaded<TrashedCollection>>(client(body).trashedCollections("http://nas/", null, 50, json))

        assertEquals(true, page.items.single().isHidden)
        assertEquals(21, page.items.single().imagesTrashedWithIt)
    }

    @Test
    fun `one image tells where it was and may be gone`() = runTest {
        val body = """{"image":${image("a")},"size":77,"deletedAt":"$deletedAt","purgeAt":"$purgeAt",
            "collections":[{"id":"m","name":"Hills"}]}"""

        val loaded = assertIs<TrashedImageResult.Loaded>(client(body).trashedImage("http://nas/", "a", json))
        assertEquals(listOf(NamedCollection("m", "Hills")), loaded.details.collections)

        val gone = client("""{"code":"content.item-not-found"}""", 404).trashedImage("http://nas/", "a", json)
        assertEquals(TrashedImageResult.Failed(ListFailure.Gone), gone)
        val refused = client("""{"code":"auth.scope-missing"}""", 403).trashedImages("http://nas/", null, 50, json)
        assertEquals(ListPageResult.Failed(ListFailure.NotAllowed), refused)
    }
}
