package io.projectmagnest.content.internal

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
import io.projectmagnest.content.ServerImage
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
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
            ImageDetails(image, StoredFile("jpeg", 9), null, false, null, null, null, mapOf("c" to "Hills"), "b", "d", GridPlace(12, 48))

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
}
