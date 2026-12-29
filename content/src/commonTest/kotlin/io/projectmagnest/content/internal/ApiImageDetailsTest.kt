package io.projectmagnest.content.internal

import io.projectmagnest.content.CompressionSettings
import io.projectmagnest.content.CompressionDetails
import kotlin.test.assertIs
import io.projectmagnest.content.ScreenshotOf
import io.projectmagnest.content.StoredFile
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.projectmagnest.content.GridPlace
import io.projectmagnest.content.ImageDetails
import io.projectmagnest.content.ImageDetailsResult
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NamedSection
import io.projectmagnest.content.ServerImage
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/** MOB-LIB-7. */
class ApiImageDetailsTest {

    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun answer(status: Int, body: String): ImageDetailsResult? =
        HttpClient(MockEngine { respond(body, HttpStatusCode.fromValue(status)) }).get("http://nas/").toDetails(json)

    private fun item(more: String) =
        """{"image":{"id":"a","width":3,"height":4,"format":"jpeg","animated":false,"animatedPreview":false,"savedAt":"2026-12-25T10:00:00Z"},
            "screenshot":false,"storage":{"storedAs":"original","keepOriginal":false,"canCompress":false,"suggestCompress":false},"size":9,"collections":[{"id":"c","name":"Hills"}]$more}"""

    private val image = ServerImage("a", 3, 4, Instant.parse("2026-12-25T10:00:00Z"))

    @Test
    fun `an image is read with its neighbours and its place`() = runTest {
        val expected =
            ImageDetails(
                image,
                StoredFile("jpeg", 9),
                collections = mapOf("c" to "Hills"),
                previousId = "b",
                nextId = "d",
                place = GridPlace(12, 48),
            )

        assertEquals(ImageDetailsResult.Loaded(expected), answer(200, item(""","previousId":"b","nextId":"d","position":12,"count":48""")))
        assertEquals(
            ImageDetailsResult.Loaded(ImageDetails(image, StoredFile("jpeg", 9), collections = mapOf("c" to "Hills"))),
            answer(200, item("")),
        )
    }

    /** MOB-LIB-8. */
    @Test
    fun `what the image is about`() = runTest {
        val about = ""","description":"From the hut","sourceUrl":"https://example.org/a","screenshotApp":"Instagram""""
        val answer = item(about).replace(""""screenshot":false""", """"screenshot":true""").replace(""""original"""", """"compressed"""")
        val details = assertIs<ImageDetailsResult.Loaded>(answer(200, answer)).details

        assertEquals("From the hut", details.description)
        assertEquals("https://example.org/a", details.sourceUrl)
        assertEquals(ScreenshotOf("Instagram"), details.screenshot)
        assertEquals(true, details.isCompressed)
    }

    @Test
    fun `refusals are told apart`() = runTest {
        fun failed(failure: ListFailure) = ImageDetailsResult.Failed(failure)

        assertEquals(failed(ListFailure.Gone), answer(404, """{"code":"content.item-not-found"}"""))
        assertEquals(null, answer(404, """{"code":"content.collection-not-found"}"""))
        assertEquals(failed(ListFailure.Unavailable), answer(404, ""))
        assertEquals(failed(ListFailure.NotAllowed), answer(403, """{"code":"auth.scope-missing"}"""))
        assertEquals(failed(ListFailure.SessionExpired), answer(401, """{"code":"auth.token-invalid"}"""))
        assertEquals(failed(ListFailure.Unavailable), answer(503, ""))
    }

    @Test
    fun `the server is told which grid the user came from`() {
        assertEquals(emptyMap(), null.toParameters())
        assertEquals(mapOf("in" to "library"), ImageGrid.Library.toParameters())
        assertEquals(mapOf("in" to "unsorted"), ImageGrid.Unsorted.toParameters())
        assertEquals(mapOf("in" to "collection", "collectionId" to "c"), ImageGrid.Collection("c").toParameters())
    }

    /** CORE-COMP-1 and 2. */
    @Test
    fun `how the file is stored`() = runTest {
        suspend fun stored(storage: String) = assertIs<ImageDetailsResult.Loaded>(
            answer(200, item("").replace(Regex(""""storage":\{[^}]*}"""), """"storage":{$storage}""")),
        ).details

        val original = stored(""""storedAs":"original","keepOriginal":false,"canCompress":true,"suggestCompress":true""")
        assertEquals(listOf(true, true, false), original.run { listOf(canCompress, isCompressingSuggested, isCompressed) })
        assertEquals(null, original.compression)

        val compressed = stored(
            """"storedAs":"compressed","keepOriginal":false,"canCompress":false,"suggestCompress":false,"maxSide":1024,"quality":95,
            "originalWidth":2400,"originalHeight":3240,"originalSize":3200000""",
        )
        assertEquals(CompressionDetails(CompressionSettings(1024, 95), 2400, 3240, 3_200_000), compressed.compression)
        assertEquals(true, compressed.isCompressed)
    }

    /** MOB-LIB-14. */
    @Test
    fun `an image is read with its section and in the grid of a section`() = runTest {
        val answer = item("").replace(""""name":"Hills"}""", """"name":"Hills","section":{"id":"s","name":"Peaks"}}""")
        val details = assertIs<ImageDetailsResult.Loaded>(answer(200, answer)).details

        assertEquals(mapOf("c" to NamedSection("s", "Peaks")), details.sections)
        assertEquals(mapOf("in" to "section", "collectionId" to "c", "sectionId" to "s"), ImageGrid.Section("c", "s").toParameters())
        assertEquals(mapOf("in" to "outside-sections", "collectionId" to "c"), ImageGrid.OutsideSections("c").toParameters())
        assertNull(answer(404, """{"code":"content.section-not-found"}"""), "once more without the grid")
    }
}
