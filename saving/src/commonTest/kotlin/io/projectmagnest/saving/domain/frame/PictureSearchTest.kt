package io.projectmagnest.saving.domain.frame

import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.Pixels
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val W = 554
private const val H = 1200
private const val LIGHT = 0xFAFAFA
private const val DARK = 0x101216

/** A generated screen of an app, half as large as a real one. */
private class Screen(private val background: Int) {
    val colors = IntArray(W * H) { background }
    private val random = Random(7)

    fun area(left: Int, top: Int, right: Int, bottom: Int, color: (x: Int, y: Int) -> Int) = apply {
        for (y in top until bottom) for (x in left until right) colors[y * W + x] = color(x - left, y - top)
    }

    /** Colours that change everywhere, with noise, like a photo. */
    fun photo(top: Int, bottom: Int, left: Int = 0, right: Int = W) = area(left, top, right, bottom) { x, y ->
        val noise = random.nextInt(20)
        rgb(60 + x * 150 / W + noise, 40 + y * 170 / (bottom - top) + noise, 200 - (x + y) * 150 / (W + H) + noise)
    }

    /** Lines of words. */
    fun text(top: Int, lines: Int, color: Int) = apply {
        repeat(lines) { line ->
            area(24, top + line * 20, W - 80, top + line * 20 + 9) { x, y -> if ((x / 3 + y / 2) % 3 == 0) color else background }
        }
    }

    fun app(ink: Int) = text(8, 1, ink).text(50, 2, ink).text(1160, 1, ink)
    fun find() = PictureSearch(Pixels(W, H, colors)).find()
}

private fun rgb(r: Int, g: Int, b: Int) = (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

/** MOB-IMG-5: the frame lies on the picture, or the search says that it does not know. */
class PictureSearchTest {

    private fun assertNear(expected: CropRect, found: CropRect?) {
        assertNotNull(found)
        val ways =
            listOf(found.left - expected.left, found.top - expected.top, found.right - expected.right, found.bottom - expected.bottom)
        assertTrue(ways.all { abs(it) <= 2 }, "$found instead of $expected")
        assertTrue(found.top >= expected.top && found.bottom <= expected.bottom, "nothing of the app: $found")
    }

    @Test
    fun `a picture in a light and in a dark app is found`() {
        listOf(LIGHT to 0x202020, DARK to 0xE0E0E0).forEach { (background, ink) ->
            val screen = Screen(background).app(ink).photo(180, 732).text(790, 6, ink)
            assertNear(CropRect.ofEdges(0, 180, W, 732), screen.find())
        }
    }

    @Test
    fun `plain margins at the sides are trimmed`() {
        val screen = Screen(LIGHT).app(0).photo(200, 700, left = 60, right = W - 60).text(760, 4, 0)
        assertNear(CropRect.ofEdges(60, 200, W - 60, 700), screen.find())
    }

    @Test
    fun `small pictures around it do not matter`() {
        val screen = Screen(DARK).app(0xE0E0E0).photo(150, 650).photo(760, 900).photo(960, 1100)
        assertNear(CropRect.ofEdges(0, 150, W, 650), screen.find())
    }

    @Test
    fun `an edge that is spread over two rows is found`() {
        val screen = Screen(LIGHT).app(0).photo(180, 732)
        val mixed = { row: Int, inside: Int ->
            for (x in 0 until W) {
                val a = screen.colors[inside * W + x]
                screen.colors[row * W + x] = rgb(
                    ((a shr 16 and 0xFF) + 0xFA) / 2,
                    ((a shr 8 and 0xFF) + 0xFA) / 2,
                    ((a and 0xFF) + 0xFA) / 2,
                )
            }
        }
        mixed(180, 181)
        mixed(731, 730)
        val found = assertNotNull(screen.find())
        assertTrue(found.top in 181..183 && found.bottom in 729..731, "$found")
    }

    // region not sure

    @Test
    fun `a mostly black photo in a dark app is not guessed`() {
        val screen = Screen(DARK).app(0xE0E0E0).area(0, 180, W, 732) { x, y -> if (x in 200..260 && y in 200..300) 0xC0A080 else 0x0A0B0E }
            .area(0, 1100, W, 1200) { x, y -> rgb(x % 200, y * 2, 90) }
        assertNull(screen.find())
    }

    @Test
    fun `a picture that fills the screen is not guessed`() {
        assertNull(Screen(DARK).photo(0, H).find())
        assertNull(Screen(DARK).photo(0, 800).text(900, 3, 0xE0E0E0).find(), "it goes on below the status bar")
    }

    @Test
    fun `two pictures of about the same height are not guessed`() {
        assertNull(Screen(LIGHT).app(0).photo(150, 550).photo(640, 1050).find())
    }

    @Test
    fun `a horizon in the picture is not taken for its edge`() {
        val screen = Screen(LIGHT).app(0).area(0, 180, W, 500) { _, _ -> 0x86B8E8 }.photo(500, 900)
        assertNull(screen.find())
    }

    @Test
    fun `text and an empty screen have no picture`() {
        assertNull(Screen(LIGHT).app(0).text(150, 45, 0).find())
        assertNull(Screen(DARK).find())
    }

    @Test
    fun `a small or tiny image is not searched`() {
        assertNull(PictureSearch(Pixels(1, 1, IntArray(1))).find())
        assertEquals(null, Screen(LIGHT).app(0).photo(300, 400).find(), "a banner is no picture")
    }

    // endregion
}
