package io.projectmagnest.libui.ui.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class TextTest {

    @Test
    fun `sizes of files`() {
        assertEquals("1 KB", fileSize(1))
        assertEquals("412 KB", fileSize(421_888))
        assertEquals("3.1 MB", fileSize(3_250_000))
        assertEquals("74 MB", fileSize(74L * 1024 * 1024))
    }

    @Test
    fun `a day`() = assertEquals("3 December 2026", day(Instant.parse("2026-12-03T12:00:00Z")))
}
