package io.projectmagnest.localimages

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.localimages.internal.DefaultScreenshotDetector
import io.projectmagnest.localimages.internal.ScreenshotSigns
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private class FakeSigns(var hasCamera: Boolean = false) : ScreenshotSigns {
    val apps = mutableMapOf("com.instagram.android" to "Instagram")
    override fun hasCamera(file: Path) = hasCamera
    override fun isScreenSize(width: Int, height: Int) = setOf(width, height) == setOf(1080, 2340)
    override fun appName(packageName: String) = apps[packageName]
}

/** MOB-IMG-4: an image counts as a screenshot only when the signs say so. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultScreenshotDetectorTest {

    private val file = Path(SystemTemporaryDirectory, "screenshot-${Random.nextLong()}")
    private val signs = FakeSigns()

    @AfterTest
    fun cleanUp() = SystemFileSystem.delete(file, mustExist = false)

    private suspend fun TestScope.detect(
        name: String? = null,
        end: ByteArray = ByteArray(0),
        width: Int? = 900,
        height: Int? = 700,
        format: ImageFormat = ImageFormat.JPEG,
        isAnimated: Boolean = false,
    ): Screenshot? {
        val content = ByteArray(100_000) + end
        SystemFileSystem.sink(file).buffered().use { it.write(content) }
        val image = LocalImage(format, content.size.toLong(), width, height, isAnimated)
        return DefaultScreenshotDetector(signs, TestDispatcherProvider(StandardTestDispatcher(testScheduler))).detect(file, image, name)
    }

    private fun samsung(app: String) =
        "\u0000\u0000Samsung_Capture_InfoScreenshot\u0000\u0000Captured_App_Info$app\u0000\u0000SEFH\u0001SEFT".encodeToByteArray()

    private fun json(text: String) = Base64.encode(text.encodeToByteArray())

    // region the name

    @Test
    fun `the names phones give are recognised together with the app`() = runTest {
        val names = mapOf(
            "Screenshot_20261225_112906_Instagram.jpg" to "Instagram",
            "Screenshot_20261225_112906_One UI Home.jpg" to "One UI Home",
            "Screenshot_20261225_112906_Instagram (1).jpg" to "Instagram",
            "Screenshot_20261225_112906_Instagram~2.jpg" to "Instagram",
            "Screenshot_20261225_112906_Галерея.png" to "Галерея",
            "Screenshot_2026-12-25-11-29-06-123_com.instagram.android.jpg" to "Instagram",
            "Screenshot_2026-12-25-11-29-06-123_com.hidden.app.jpg" to null,
            "Screenshot_2026-12-25-11-29-06-12_0123456789abcdef0123456789abcdef.jpg" to null,
            "Screenshot_20261225-112906.png" to null,
            "Screenshot 2026-12-25 at 11.29.06.png" to null,
            "screenshot_20261225" to null,
        )

        names.forEach { (name, app) -> assertEquals(Screenshot(app), detect(name), name) }
    }

    @Test
    fun `other names say nothing`() = runTest {
        val names = listOf(
            null,
            "",
            "25.png",
            "IMG_20261225_112906.jpg",
            "Screenshot.png",
            "Screenshot tutorial.jpg",
            "My Screenshot_20261225_112906.jpg",
            "Screenshot_123456789012.jpg",
        )

        names.forEach { assertNull(detect(it), "$it") }
    }

    @Test
    fun `an app name is cut to what the server takes`() = runTest {
        val app = detect("Screenshot_20261225_112906_${"z".repeat(230)}.jpg")!!.app

        assertEquals("z".repeat(100), app)
        assertEquals(Screenshot("Insta gram"), detect("Screenshot_20261225_112906_Insta\u0007 gram.jpg"))
    }

    // endregion

    // region Samsung's block

    @Test
    fun `the block at the end of the file names the app`() = runTest {
        assertEquals(Screenshot("Instagram"), detect("25.jpg", samsung(json("""{"id":"a.b","packageName":"com.instagram.android"}"""))))
        assertEquals(Screenshot("Instagram"), detect("25.jpg", samsung(json("""{"app":"com.instagram.android"}""").trimEnd('='))))
        assertEquals(Screenshot("Instagram"), detect("25.jpg", samsung("""{"packageName":"com.instagram.android"}""")))
    }

    @Test
    fun `a block that looks different still marks a screenshot`() = runTest {
        val contents = listOf("", "????", json("no json at all"), "A".repeat(10_000), json("""{"packageName":"com.hidden.app"}"""))

        contents.forEach { assertEquals(Screenshot(null), detect("25.jpg", samsung(it)), it.take(40)) }
        assertEquals(Screenshot(null), detect("25.jpg", "Samsung_Capture_Info".encodeToByteArray()))
    }

    @Test
    fun `the app of the name comes before the one of the block`() = runTest {
        signs.apps["com.instagram.android"] = "Label"

        val block = samsung(json("""{"packageName":"com.instagram.android"}"""))

        assertEquals(Screenshot("Instagram"), detect("Screenshot_20261225_112906_Instagram.jpg", block))
        assertEquals(Screenshot("Label"), detect("Screenshot_20261225_112906.jpg", block))
    }

    // endregion

    // region size and camera

    @Test
    fun `an image of exactly the size of the screen is a screenshot`() = runTest {
        assertEquals(Screenshot(null), detect(width = 1080, height = 2340))
        assertEquals(Screenshot(null), detect(width = 2340, height = 1080, format = ImageFormat.PNG))
        assertNull(detect(width = 1080, height = 2339))
        assertNull(detect(width = 1080, height = 2340, format = ImageFormat.WEBP))
        assertNull(detect(width = null, height = null))
    }

    @Test
    fun `a photo of a camera is never a screenshot`() = runTest {
        signs.hasCamera = true

        assertNull(detect("Screenshot_20261225_112906_Instagram.jpg", samsung(""), width = 1080, height = 2340))
    }

    @Test
    fun `an animated image is never a screenshot`() = runTest {
        assertNull(detect("Screenshot_20261225_112906.png", width = 1080, height = 2340, format = ImageFormat.PNG, isAnimated = true))
    }

    // endregion
}
