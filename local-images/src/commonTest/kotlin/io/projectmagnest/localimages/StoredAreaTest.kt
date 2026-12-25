package io.projectmagnest.localimages

import io.projectmagnest.localimages.internal.StoredArea
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** MOB-IMG-6: the frame is set on the upright image, the file may hold it in any of eight ways. */
class StoredAreaTest {

    /** Follows one corner pixel of the file to the screen, as the definition of the metadata says. */
    private fun shown(x: Int, y: Int, isFlipped: Boolean, degrees: Int, width: Int, height: Int): Pair<Int, Int> {
        val flippedX = if (isFlipped) width - 1 - x else x
        return when (degrees) {
            90 -> height - 1 - y to flippedX
            180 -> width - 1 - flippedX to height - 1 - y
            270 -> y to width - 1 - flippedX
            else -> flippedX to y
        }
    }

    @Test
    fun `every pixel of the stored part is shown inside of the frame`() {
        val (width, height) = 40 to 30
        for (isFlipped in listOf(false, true)) {
            for (degrees in listOf(0, 90, 180, 270)) {
                val crop = CropRect(3, 5, 7, 11)
                val stored = StoredArea.of(crop, isFlipped, degrees, width, height)!!

                val pixels = (stored.left until stored.right).flatMap { x ->
                    (stored.top until stored.bottom).map { y -> shown(x, y, isFlipped, degrees, width, height) }
                }

                val expected = (crop.left until crop.right).flatMap { x -> (crop.top until crop.bottom).map { y -> x to y } }
                assertEquals(expected.toSet(), pixels.toSet(), "$isFlipped $degrees")
            }
        }
    }

    @Test
    fun `a frame outside of the image is refused`() {
        assertNull(StoredArea.of(CropRect(30, 0, 20, 10), false, 0, 40, 30))
        assertNull(StoredArea.of(CropRect(0, 0, 35, 10), false, 90, 40, 30), "it is only 30 wide when shown")
        assertNull(StoredArea.of(CropRect(0, 0, 0, 10), false, 0, 40, 30))
    }
}
