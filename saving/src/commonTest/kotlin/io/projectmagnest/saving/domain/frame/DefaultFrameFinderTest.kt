package io.projectmagnest.saving.domain.frame

import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private class FakeBars(private val heights: BarHeights?) : SystemBars {
    override fun of(width: Int, height: Int) = heights
}

/** MOB-IMG-5: where the frame starts. */
class DefaultFrameFinderTest {

    private suspend fun find(bars: BarHeights?, width: Int? = 1080, height: Int? = 2340) =
        DefaultFrameFinder(FakeBars(bars)).find(Path("/d/0"), LocalImage(ImageFormat.JPEG, 5, width, height, isAnimated = false))

    @Test
    fun `an unsure frame leaves out the bars of this phone`() = runTest {
        assertEquals(FoundFrame(CropRect.ofEdges(0, 88, 1080, 2214), isSure = false), find(BarHeights(88, 126)))
    }

    @Test
    fun `for the screen of another phone the usual heights count`() = runTest {
        assertEquals(CropRect.ofEdges(0, 91, 1080, 2292), find(null)?.rect)
    }

    @Test
    fun `strange bars never take the whole screen`() = runTest {
        assertEquals(CropRect.ofEdges(0, 25, 100, 75), find(BarHeights(5000, 5000), 100, 100)?.rect)
        assertNull(find(null, width = null, height = null))
    }
}
