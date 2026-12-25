package io.projectmagnest.library.ui.screen

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class LibraryGridTest {

    @Test
    fun `only extremely tall and wide images are cropped`() {
        assertEquals(0.8f, gridRatio(800, 1000))
        assertEquals(1.5f, gridRatio(1500, 1000))
        assertEquals(0.5f, gridRatio(300, 3000))
        assertEquals(2f, gridRatio(3000, 300))
        assertEquals(1f, gridRatio(0, 0))
    }

    @Test
    fun `a phone has two columns also when it is narrow`() {
        assertContentEquals(intArrayOf(156, 156), columnWidths(available = 328, spacing = 16, minWidth = 200))
        assertContentEquals(intArrayOf(172, 171), columnWidths(available = 359, spacing = 16, minWidth = 200))
    }

    @Test
    fun `a wide screen has as many as fit`() {
        assertEquals(3, columnWidths(available = 632, spacing = 16, minWidth = 200).size)
        assertEquals(5, columnWidths(available = 1100, spacing = 16, minWidth = 200).size)
    }
}
