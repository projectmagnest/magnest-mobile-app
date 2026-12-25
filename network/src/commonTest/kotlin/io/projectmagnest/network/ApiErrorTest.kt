package io.projectmagnest.network

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ApiErrorTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `the code and message and details of the envelope are read`() {
        val body = """{"error":{"error":"ITEM_STATUS_CHANGED","message":"no longer open","details":["a"]},"timestamp":"t"}"""

        val details = assertNotNull(parseApiError(body, json))

        assertEquals("ITEM_STATUS_CHANGED", details.error)
        assertEquals("no longer open", details.message)
        assertEquals("[\"a\"]", details.details.toString())
    }

    @Test
    fun `an empty body and an html page and a foreign json all read as no error`() {
        listOf("", "<html>bad gateway</html>", """{"message":"not the envelope"}""").forEach { assertNull(parseApiError(it, json), it) }
    }
}
