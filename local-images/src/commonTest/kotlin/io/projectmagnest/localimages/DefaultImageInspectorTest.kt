package io.projectmagnest.localimages

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.localimages.internal.DefaultImageInspector
import io.projectmagnest.localimages.internal.SizeReader
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Stands in for the platform's decoder. */
private class FakeSizeReader(var size: Pair<Int, Int>? = 40 to 30) : SizeReader {
    override fun read(file: Path) = size
}

class DefaultImageInspectorTest {

    private val file = Path(SystemTemporaryDirectory, "inspector-${Random.nextLong()}")
    private val sizes = FakeSizeReader()

    @AfterTest
    fun cleanUp() = SystemFileSystem.delete(file, mustExist = false)

    private suspend fun TestScope.inspect(content: ByteArray): LocalImage? {
        SystemFileSystem.sink(file).buffered().use { it.write(content) }
        return DefaultImageInspector(sizes, TestDispatcherProvider(StandardTestDispatcher(testScheduler))).inspect(file)
    }

    @Test
    fun `an image is described by its content`() = runTest {
        val jpeg = bytes(0xFF, 0xD8, 0xFF, 0xE1) + ByteArray(96)

        assertEquals(LocalImage(ImageFormat.JPEG, 100, 40, 30, isAnimated = false), inspect(jpeg))
    }

    @Test
    fun `text that calls itself an image is refused`() = runTest {
        assertNull(inspect("not an image".encodeToByteArray()))
        assertNull(inspect(ByteArray(0)))
    }

    @Test
    fun `a damaged image is refused but an avif this phone cannot read is not`() = runTest {
        sizes.size = null

        assertNull(inspect(bytes(0xFF, 0xD8, 0xFF, 0xE1) + ByteArray(96)))
        assertEquals(null, inspect(ftyp("avif", "mif1") + ByteArray(80))!!.width)
    }

    @Test
    fun `a file that is gone is no image`() = runTest {
        assertNull(DefaultImageInspector(sizes, TestDispatcherProvider(StandardTestDispatcher(testScheduler))).inspect(file))
    }

    // region animation

    @Test
    fun `a gif moves from its second frame on`() = runTest {
        val head = "GIF89a".encodeToByteArray() + bytes(1, 0, 1, 0, 0x80, 0, 0) + ByteArray(6)
        val delay = bytes(0x21, 0xF9, 4, 0, 0, 0, 0, 0)
        val frame = bytes(0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 0x44, 1, 0)

        assertEquals(false, inspect(head + delay + frame + bytes(0x3B))!!.isAnimated)
        assertEquals(true, inspect(head + delay + frame + delay + frame + bytes(0x3B))!!.isAnimated)
        assertEquals(false, inspect(head + delay + frame)!!.isAnimated, "cut off after the first frame")
    }

    @Test
    fun `a png moves when it says so before the image data`() = runTest {
        val signature = bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        fun chunk(name: String, size: Int) = bytes(0, 0, 0, size) + name.encodeToByteArray() + ByteArray(size + 4)

        assertEquals(true, inspect(signature + chunk("IHDR", 13) + chunk("acTL", 8) + chunk("IDAT", 4))!!.isAnimated)
        assertEquals(false, inspect(signature + chunk("IHDR", 13) + chunk("IDAT", 4) + chunk("acTL", 8))!!.isAnimated)
    }

    @Test
    fun `a webp and an avif say it in their head`() = runTest {
        fun webp(flags: Int) = "RIFF0000WEBPVP8X0000".encodeToByteArray() + bytes(flags) + ByteArray(20)

        assertEquals(true, inspect(webp(0x12))!!.isAnimated)
        assertEquals(false, inspect(webp(0x10))!!.isAnimated)
        assertEquals(true, inspect(ftyp("avis", "avif") + ByteArray(40))!!.isAnimated)
        assertEquals(false, inspect(ftyp("avif", "mif1") + ByteArray(40))!!.isAnimated)
    }

    // endregion
}
