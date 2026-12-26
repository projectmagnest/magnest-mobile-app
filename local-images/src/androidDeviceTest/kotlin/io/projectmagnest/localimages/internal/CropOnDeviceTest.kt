package io.projectmagnest.localimages.internal

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.io.files.Path
import org.junit.runner.RunWith
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.localimages.CropRect
import java.io.File
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOB-IMG-5 and 6 with real, generated images: what is cut out, and what of the file does not come along. */
@RunWith(AndroidJUnit4::class)
class CropOnDeviceTest {

    private val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "crop-test").apply { mkdirs() }
    private val source = File(folder, "source")
    private val target = File(folder, "target")
    private val renderer = AndroidImageRenderer(
        object : DispatcherProvider {
            override val default: CoroutineDispatcher = Dispatchers.Default
            override val io: CoroutineDispatcher = Dispatchers.IO
        },
    )

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun write(bitmap: Bitmap, format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG) =
        source.outputStream().use { bitmap.compress(format, 100, it) }

    private fun crop(crop: CropRect) = runBlocking { renderer.crop(Path(source.path), Path(target.path), crop) }
    private fun result() = BitmapFactory.decodeFile(target.path)!!

    /** Four fields of 100 x 100: red, green, blue, white. */
    private fun fields(): Bitmap {
        val pixels = IntArray(200 * 200) { i ->
            val isRight = i % 200 >= 100
            val isLow = i / 200 >= 100
            if (isLow) if (isRight) Color.WHITE else Color.BLUE else if (isRight) {
                Color.GREEN
            } else {
                Color.RED
            }
        }
        return Bitmap.createBitmap(pixels, 200, 200, Bitmap.Config.ARGB_8888)
    }

    private fun assertColor(expected: Int, actual: Int, message: String) {
        val isClose = listOf<(Int) -> Int>(Color::red, Color::green, Color::blue).all { abs(it(expected) - it(actual)) < 40 }
        assertTrue(isClose, "$message: ${Integer.toHexString(actual)}")
    }

    @Test
    fun aPngIsCutExactly() {
        val bitmap = Bitmap.createBitmap(300, 5000, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(300 * 5000) { Color.rgb(it % 251, it / 300 % 256, it / 300 / 256) }
        bitmap.setPixels(pixels, 0, 300, 0, 0, 300, 5000)
        bitmap.setHasAlpha(false)
        write(bitmap, Bitmap.CompressFormat.PNG)

        assertTrue(crop(CropRect(20, 30, 200, 4900)))

        val cut = IntArray(200 * 4900).also { result().getPixels(it, 0, 200, 0, 0, 200, 4900) }
        assertContentEquals(IntArray(200 * 4900) { pixels[(it / 200 + 30) * 300 + it % 200 + 20] }, cut)
        assertEquals("image/png", typeOf(target))
    }

    @Test
    fun everyOrientationIsTurnedUpright() {
        // The colour the upper left field has on the screen, by the number in the metadata.
        val expected = listOf(Color.RED, Color.GREEN, Color.WHITE, Color.BLUE, Color.RED, Color.BLUE, Color.WHITE, Color.GREEN)
        expected.forEachIndexed { index, color ->
            write(fields())
            ExifInterface(source).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, "${index + 1}")
                saveAttributes()
            }

            assertTrue(crop(CropRect(10, 10, 80, 60)))

            val cut = result()
            assertEquals(80 to 60, cut.width to cut.height)
            assertColor(color, cut.getPixel(5, 5), "orientation ${index + 1}")
            assertColor(color, cut.getPixel(75, 55), "orientation ${index + 1}")
            assertEquals(0, ExifInterface(target).rotationDegrees)
        }
    }

    @Test
    fun onlyDatePlaceAndCameraComeAlong() {
        write(fields())
        ExifInterface(source).apply {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:25 11:29:06")
            setAttribute(ExifInterface.TAG_MODEL, "Camera 1")
            setLatLong(50.45, 30.52)
            setAttribute(ExifInterface.TAG_USER_COMMENT, "private remark")
            setAttribute(ExifInterface.TAG_MAKER_NOTE, "maker note")
            setAttribute(ExifInterface.TAG_XMP, "<x:xmpmeta/>")
            saveAttributes()
        }
        source.appendBytes("Samsung_Capture_Info".encodeToByteArray())

        assertTrue(crop(CropRect(0, 0, 100, 100)))

        val exif = ExifInterface(target)
        assertEquals("2026:12:25 11:29:06", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals("Camera 1", exif.getAttribute(ExifInterface.TAG_MODEL))
        assertEquals(50.45, exif.latLong!![0], 0.001)
        assertNull(exif.getAttribute(ExifInterface.TAG_XMP))
        assertFalse(exif.hasThumbnail())
        val text = target.readBytes().decodeToString()
        listOf("private remark", "maker note", "xmpmeta", "Samsung_Capture_Info").forEach { assertFalse(it in text, it) }
    }

    @Test
    fun aTransparentWebpBecomesPngAndAnotherOneJpeg() {
        val lossless = if (Build.VERSION.SDK_INT >=
            30
        ) {
            Bitmap.CompressFormat.WEBP_LOSSLESS
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        write(fields().copy(Bitmap.Config.ARGB_8888, true).apply { setPixel(20, 20, Color.TRANSPARENT) }, lossless)
        assertTrue(crop(CropRect(10, 10, 50, 50)))
        assertEquals("image/png", typeOf(target))
        assertEquals(0, Color.alpha(result().getPixel(10, 10)))

        write(fields().apply { setHasAlpha(false) }, lossless)
        assertTrue(crop(CropRect(10, 10, 50, 50)))
        assertEquals("image/jpeg", typeOf(target))
    }

    /** 72 megapixels, cut to 70: more than an app may hold in its own memory. */
    @Test
    fun aVeryLargePartIsScaledDown() {
        val bitmap = Bitmap.createBitmap(8000, 9000, Bitmap.Config.RGB_565)
        bitmap.eraseColor(Color.BLUE)
        write(bitmap)
        bitmap.recycle()

        assertTrue(crop(CropRect(0, 100, 8000, 8800)))

        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(target.path, it) }
        val pixels = size.outWidth.toLong() * size.outHeight
        assertTrue(pixels in 49_900_000..50_000_000, "$pixels")
        assertEquals(8000.0 / 8800, size.outWidth.toDouble() / size.outHeight, 0.001)
    }

    @Test
    fun aFrameOutsideOrADamagedFileLeavesNothingBehind() {
        write(fields())
        assertFalse(crop(CropRect(150, 0, 100, 100)))
        assertFalse(target.exists())

        source.writeBytes(source.readBytes().copyOf(200))
        assertFalse(crop(CropRect(0, 0, 100, 100)))
        assertFalse(target.exists())
    }

    private fun typeOf(file: File) =
        BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(file.path, it) }.outMimeType
}
