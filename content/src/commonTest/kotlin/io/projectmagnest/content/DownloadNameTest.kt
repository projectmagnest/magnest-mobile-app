package io.projectmagnest.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/** MOB-LIB-10, the server's rule (CORE-ITEM-6). */
class DownloadNameTest {

    private val saved = Instant.parse("2026-12-03T10:05:09.123Z")

    @Test
    fun `the title comes first and then the name of the upload and then the day`() {
        assertEquals("First light", downloadName("First light", "IMG_1.jpg", saved))
        assertEquals("IMG_1.2", downloadName(null, "IMG_1.2.jpg", saved))
        assertEquals("IMG_1", downloadName(" ", "IMG_1", saved))
        assertEquals("Image 2026-12-03 10.05.09", downloadName(null, null, saved))
        assertEquals("Image 2026-12-03 10.05.09", downloadName("..", "", saved))
    }

    @Test
    fun `characters that lead out of the folder are replaced`() {
        assertEquals("_.._a_b_", downloadName("/../a:b?", null, saved))
        assertEquals("a_b", downloadName("a\nb", null, saved))
    }

    @Test
    fun `long names are cut so that a phone takes them`() {
        assertEquals(150, downloadName("a".repeat(400), null, saved).length)
        val name = downloadName("\uD83C\uDF04".repeat(100), null, saved)
        assertTrue(name.encodeToByteArray().size <= 200)
        assertEquals(name, name.encodeToByteArray().decodeToString())
    }
}
