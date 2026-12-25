package io.projectmagnest.network

import kotlinx.serialization.json.Json
import io.projectmagnest.network.dto.ProblemDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ApiErrorTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `the code and texts and waiting time of problem details are read`() {
        val body = """{"type":"about:blank","title":"Too many","status":429,"code":"setup.too-many-requests","retryAfterSeconds":12}"""

        assertEquals(ProblemDto("setup.too-many-requests", title = "Too many", retryAfterSeconds = 12), parseApiError(body, json))
    }

    @Test
    fun `an empty body and an html page and a foreign json all read as no error`() {
        listOf("", "<html>bad gateway</html>", """{"message":"no code"}""").forEach { assertNull(parseApiError(it, json), it) }
    }
}
