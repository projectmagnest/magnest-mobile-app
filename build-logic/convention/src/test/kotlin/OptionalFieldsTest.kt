import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OptionalFieldsTest {

    private val description = """
        components:
          schemas:
            Collection:
              properties:
                hidden:
                  type: boolean
              required:
              - hidden
              - id
              type: object
            Page:
              required:
              - hidden
    """.trimIndent()

    @Test
    fun `only the named field of the named schema becomes optional`() {
        assertEquals(description.replaceFirst("      - hidden\n", ""), withOptionalFields(description, mapOf("Collection" to listOf("hidden"))))
    }

    @Test
    fun `without fields nothing changes`() {
        assertEquals(description, withOptionalFields(description, emptyMap()))
    }

    @Test
    fun `a field that is not required any more fails the build`() {
        assertThrows(IllegalStateException::class.java) { withOptionalFields(description, mapOf("Page" to listOf("id"))) }
        assertThrows(IllegalStateException::class.java) { withOptionalFields(description, mapOf("Gone" to listOf("id"))) }
    }
}
