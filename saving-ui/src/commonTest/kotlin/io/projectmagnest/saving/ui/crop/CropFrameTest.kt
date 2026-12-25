package io.projectmagnest.saving.ui.crop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.projectmagnest.localimages.CropRect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** MOB-IMG-5: the frame is moved by its corners and edges. */
class CropFrameTest {

    private val frame = CropRect.ofEdges(100, 200, 900, 1200)
    private fun moved(handle: CropHandle, x: Float, y: Float) = frame.moved(handle, x, y, width = 1080, height = 2340)

    @Test
    fun `a corner moves two sides and an edge one`() {
        assertEquals(CropRect.ofEdges(50, 260, 900, 1200), moved(CropHandle.TOP_LEFT, 50.4f, 259.6f))
        assertEquals(CropRect.ofEdges(100, 200, 1000, 2000), moved(CropHandle.BOTTOM_RIGHT, 1000f, 2000f))
        assertEquals(CropRect.ofEdges(300, 200, 900, 1200), moved(CropHandle.LEFT, 300f, 5f))
        assertEquals(CropRect.ofEdges(100, 200, 900, 700), moved(CropHandle.BOTTOM, 5f, 700f))
    }

    @Test
    fun `the frame stays inside of the image`() {
        assertEquals(CropRect.ofEdges(0, 0, 900, 1200), moved(CropHandle.TOP_LEFT, -500f, -500f))
        assertEquals(CropRect.ofEdges(100, 200, 1080, 2340), moved(CropHandle.BOTTOM_RIGHT, 9999f, 9999f))
    }

    @Test
    fun `the frame never turns over or becomes too small`() {
        assertEquals(CropRect.ofEdges(783, 1083, 900, 1200), moved(CropHandle.TOP_LEFT, 5000f, 5000f))
        assertEquals(CropRect.ofEdges(100, 200, 217, 317), moved(CropHandle.BOTTOM_RIGHT, -1f, -1f))
        val icon = CropRect.whole(1, 30)
        assertEquals(CropRect(0, 29, 1, 1), icon.moved(CropHandle.TOP_LEFT, 9f, 99f, 1, 30))
    }

    @Test
    fun `a finger takes the nearest corner and else an edge`() {
        val shown = Rect(100f, 100f, 300f, 500f)

        assertEquals(CropHandle.TOP_LEFT, CropHandle.at(Offset(90f, 115f), shown, 24f))
        assertEquals(CropHandle.BOTTOM_RIGHT, CropHandle.at(Offset(310f, 510f), shown, 24f))
        assertEquals(CropHandle.LEFT, CropHandle.at(Offset(110f, 300f), shown, 24f))
        assertEquals(CropHandle.TOP, CropHandle.at(Offset(200f, 80f), shown, 24f))
        assertNull(CropHandle.at(Offset(200f, 300f), shown, 24f), "the middle is for swiping")
        assertNull(CropHandle.at(Offset(200f, 60f), shown, 24f))
    }
}
