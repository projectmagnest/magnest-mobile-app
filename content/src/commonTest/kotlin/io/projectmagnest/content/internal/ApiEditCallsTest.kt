package io.projectmagnest.content.internal

import kotlin.time.Instant
import io.projectmagnest.content.PlaceInCollection
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.projectmagnest.content.ListFailure
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class ApiEditCallsTest {

    private suspend fun answer(status: Int, body: String = "") =
        HttpClient(MockEngine { respond(body, HttpStatusCode.fromValue(status)) }).get("http://nas/")
            .toEditAnswer(Json { ignoreUnknownKeys = true }) { "read" }

    private fun problem(code: String) = """{"code":"$code"}"""

    @Test
    fun `answers are told apart`() = runTest {
        assertEquals(EditAnswer.Done("read"), answer(200))
        assertEquals(EditAnswer.Refused(ListFailure.SessionExpired, null), answer(401, problem("auth.token-invalid")))
        assertEquals(EditAnswer.Refused(ListFailure.NotAllowed, "auth.scope-missing"), answer(403, problem("auth.scope-missing")))
        assertEquals(EditAnswer.Refused(ListFailure.Gone, "content.item-not-found"), answer(404, problem("content.item-not-found")))
        assertEquals(EditAnswer.Refused(ListFailure.Unavailable, "content.title-invalid"), answer(422, problem("content.title-invalid")))
    }

    @Test
    fun `an answer that does not come from the server says nothing about the change`() = runTest {
        assertEquals(EditAnswer.Lost, answer(502, "<html>"))
        assertEquals(EditAnswer.Lost, answer(404, "<html>"))
        assertEquals(EditAnswer.Lost, answer(500, problem("internal")))
    }

    @Test
    fun `an image that was taken out returns to its section`() {
        val places =
            mapOf("a" to PlaceInCollection(Instant.fromEpochSeconds(5), "p"), "b" to PlaceInCollection(Instant.fromEpochSeconds(6)))
        assertEquals<Map<String, PlaceInCollection?>>(places, placesOf(additionsOf(places).items))
    }
}
