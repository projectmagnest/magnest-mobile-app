package io.projectmagnest.saving.domain.frame

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.PixelReader
import io.projectmagnest.localimages.Pixels
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private class FakeBars(private val heights: BarHeights?) : SystemBars {
    override fun of(width: Int, height: Int) = heights
}

private class FakeReader(private val pixels: Pixels?) : PixelReader {
    override suspend fun read(file: Path, side: Int) = pixels
}

/** MOB-IMG-5: where the frame starts. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultFrameFinderTest {

    private suspend fun TestScope.find(bars: BarHeights?, width: Int? = 1080, height: Int? = 2340, pixels: Pixels? = null) =
        DefaultFrameFinder(
            FakeBars(bars),
            FakeReader(pixels),
            TestDispatcherProvider(StandardTestDispatcher(testScheduler)),
        ).find(Path("/d/0"), LocalImage(ImageFormat.JPEG, 5, width, height, isAnimated = false))

    @Test
    fun `an unsure frame leaves out the bars of this phone`() = runTest {
        assertEquals(FoundFrame(CropRect.ofEdges(0, 88, 1080, 2214), isSure = false), find(BarHeights(88, 126)))
    }

    @Test
    fun `for the screen of another phone the usual heights count`() = runTest {
        assertEquals(CropRect.ofEdges(0, 91, 1080, 2292), find(null)?.rect)
    }

    @Test
    fun `a picture that was found is told in pixels of the whole screenshot`() = runTest {
        val random = Random(1)
        val pixels = Pixels(100, 200, IntArray(100 * 200) { if (it / 100 in 40 until 140) random.nextInt(0xFFFFFF) else 0xFFFFFF })

        assertEquals(FoundFrame(CropRect.ofEdges(0, 410, 1000, 1390), isSure = true), find(null, 1000, 2000, pixels))
    }

    @Test
    fun `strange bars never take the whole screen`() = runTest {
        assertEquals(CropRect.ofEdges(0, 25, 100, 75), find(BarHeights(5000, 5000), 100, 100)?.rect)
        assertNull(find(null, width = null, height = null))
    }
}
