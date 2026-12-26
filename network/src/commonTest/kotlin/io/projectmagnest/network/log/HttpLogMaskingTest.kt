package io.projectmagnest.network.log

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

class HttpLogMaskingTest {

    @Test
    fun `a bearer header keeps its scheme and a short prefix only`() {
        val masked = HttpLogMasking.mask("Authorization: Bearer fake-access-123456789")

        assertEquals("Authorization: Bearer fake…(masked)", masked)
    }

    @Test
    fun `a short secret shows nothing of itself`() {
        assertEquals("Authorization: Bearer …(masked)", HttpLogMasking.mask("Authorization: Bearer abcd"))
    }

    @Test
    fun `secret json fields are masked wherever they appear in a body`() {
        val body = """{"email":"user@example.test","password":"hunter22","data":{"accessToken":"abcdef123","refreshToken":"zyxw987"}}"""

        val masked = HttpLogMasking.mask(body)

        assertFalse(masked.contains("hunter22"), masked)
        assertFalse(masked.contains("abcdef123"), masked)
        assertFalse(masked.contains("zyxw987"), masked)
        assertTrue(masked.contains("\"email\":\"user@example.test\""), "non-secret fields stay readable")
    }

    @Test
    fun `field names match case insensitively and tolerate spaces around the colon`() {
        val masked = HttpLogMasking.mask("""{"PASSWORD" : "hunter22"}""")

        assertFalse(masked.contains("hunter22"), masked)
    }

    @Test
    fun `a line without secrets is returned unchanged`() {
        val line = "--> GET https://api.example.test/v1/items?page=2"

        assertEquals(line, HttpLogMasking.mask(line))
    }

    @Test
    fun `a cookie header is masked as a whole`() {
        val masked = HttpLogMasking.mask("Cookie: session=abcdef; theme=light")

        assertFalse(masked.contains("abcdef"), masked)
    }

    @Test
    fun `every header line of a whole message is masked and the rest stays`() {
        val message = "--> GET https://api.example.test/v1/items\nAccept: application/json\n" +
            "Authorization: Bearer fake-access-123\n--> END GET"

        val masked = HttpLogMasking.mask(message)

        assertEquals(message.replace("fake-access-123", "fake…(masked)"), masked)
    }

    @Test
    fun `a secret in a url is masked`() {
        val masked = HttpLogMasking.mask("--> GET https://api.example.test/v1/files?page=2&access_token=abcdef-123456789&size=9 HTTP/1.1")

        assertEquals("--> GET https://api.example.test/v1/files?page=2&access_token=abcd…(masked)&size=9 HTTP/1.1", masked)
    }

    @Test
    fun `the one-time code of a sign-in is masked in an address and the code of an error stays readable`() {
        val address = HttpLogMasking.mask("io.projectmagnest.android:/connected?code=abcdefghijklmnop&state=x")
        val body = HttpLogMasking.mask("""{"code":"auth.code-invalid","codeVerifier":"abcdefghijklmnop"}""")

        assertFalse("efghijklmnop" in address, address)
        assertFalse("efghijklmnop" in body, body)
        assertTrue("auth.code-invalid" in body, body)
    }

    @Test
    fun `what tells about the images of the user is not in the log`() {
        val masked = HttpLogMasking.mask(
            "--> POST http://192.168.1.20/api/v1/images?mode=original&fileName=Anna%20at%20the%20doctor.jpg&size=1",
        )

        assertFalse("Anna" in masked || "doctor" in masked, masked)
        assertTrue("mode=original" in masked && "size=1" in masked, masked)
    }

    @Test
    fun `titles and descriptions and names in a body are not in the log`() {
        val body = """{"image":{"id":"i1","title":"Anna \"at\" the \\ doctor","width":3},"description" : "her\nknee",""" +
            """"collections":[{"id":"c1","name":"Health"}],"sourceUrl":"https://clinic.test/anna","size":9}"""

        val masked = HttpLogMasking.mask(body)

        listOf("Anna", "at", "doctor", "knee", "Health", "clinic").forEach { assertFalse("$it\"" in masked || "$it " in masked, masked) }
        assertTrue("\"id\":\"i1\"" in masked && "\"width\":3" in masked && "\"size\":9" in masked, masked)
    }

    @Test
    fun `a title that was cut off is masked and a long one does not take the app down`() {
        assertFalse("Anna" in HttpLogMasking.mask("""{"title":"Anna at the"""))

        val long = HttpLogMasking.mask("""{"description":"${"a\\n".repeat(20_000)}","id":"i1"}""")

        assertEquals("""{"description":"…(masked)","id":"i1"}""", long)
    }

    @Test
    fun `a missing title stays readable`() {
        assertEquals("""{"title":null}""", HttpLogMasking.mask("""{"title":null}"""))
    }
}
