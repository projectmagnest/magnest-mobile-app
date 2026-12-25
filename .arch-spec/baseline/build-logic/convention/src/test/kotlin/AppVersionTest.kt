import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    @Test
    fun `parses the one line and ignores the rest`() {
        assertEquals(AppVersion(1, 2, 95), AppVersion.parse("# owned by CI\n VERSION_NAME = 9\nVERSION_NAME=1.2.95\n"))
    }

    @Test
    fun `code follows the name`() {
        assertEquals(1_020_950, AppVersion(1, 2, 95).code)
        assertTrue(AppVersion(1, 3, 0).code > AppVersion(1, 2, 999).code)
        assertTrue(AppVersion(2, 0, 0).code > AppVersion(1, 99, 999).code)
    }

    @Test
    fun `only the label carries the test marker`() {
        val version = AppVersion(0, 1, 0)
        assertEquals("0.1.0", version.name)
        assertEquals("0.1.0-test", version.label(isRelease = false))
        assertEquals("0.1.0", version.label(isRelease = true))
    }

    @Test
    fun `rejects a missing, malformed or oversized version`() {
        assertThrows(IllegalStateException::class.java) { AppVersion.parse("") }
        for (bad in listOf("1.2", "1.2.3.4", "1.2.x", "1.2.-3", "1.2.3-test", "100.0.0", "1.100.0", "1.0.1000")) {
            assertThrows(bad, IllegalArgumentException::class.java) { AppVersion.parse("VERSION_NAME=$bad") }
        }
    }
}
