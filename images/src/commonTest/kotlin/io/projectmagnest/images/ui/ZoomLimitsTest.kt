package io.projectmagnest.images.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** MOB-LIB-7. */
class ZoomLimitsTest {

    private val phone = IntSize(1000, 2000)

    @Test
    fun `a large image can be seen pixel by pixel`() {
        assertEquals(ZoomLimits(doubleTap = 0.25f, max = 2f), zoomLimits(Size(10_000f, 20_000f), phone))
    }

    @Test
    fun `a small image can be zoomed too`() {
        assertEquals(ZoomLimits(doubleTap = 25f, max = 30f), zoomLimits(Size(100f, 200f), phone))
    }

    @Test
    fun `a double tap makes a long screenshot as wide as the screen`() {
        assertEquals(1f, zoomLimits(Size(1000f, 16_000f), phone).doubleTap)
    }

    @Test
    fun `the file is only needed when it shows more than the preview`() {
        assertTrue(Size(1000f, 800f).isAsSharpAs(Size(1200f, 960f)))
        assertFalse(Size(1000f, 800f).isAsSharpAs(Size(4000f, 3200f)))
        assertFalse(Size.Unspecified.isAsSharpAs(Size(100f, 100f)))
        assertFalse(null.isAsSharpAs(Size(100f, 100f)))
    }
}
