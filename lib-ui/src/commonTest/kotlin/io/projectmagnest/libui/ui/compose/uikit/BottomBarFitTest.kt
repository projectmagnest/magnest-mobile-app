package io.projectmagnest.libui.ui.compose.uikit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** MOB-LIB-1. One pixel is one dp here. The names have the widths of the app's font at 15 sp. */
class BottomBarFitTest {

    private val sizes = BottomBarSizes(
        circle = 48,
        icon = 22,
        iconToLabel = 8,
        edge = 20,
        minEdge = 8,
        pillStart = 16,
        pillEnd = 20,
        minPillSide = 12,
        minGap = 4,
        maxRow = 480,
    )
    private val three = listOf(51, 82, 60)
    private val four = listOf(43, 51, 82, 60)

    private fun fit(width: Int, labels: List<Int>) = BottomBarFit.of(width, labels, sizes)
    private fun selected(index: Int, count: Int) = List(count) { if (it == index) 1f else 0f }

    private fun assertInside(width: Int, fit: BottomBarFit, progress: List<Float>) {
        val slots = fit.slots(progress)
        assertTrue(slots.all { it.width >= sizes.circle }, "$slots")
        assertTrue(slots.first().x >= sizes.minEdge, "$slots")
        assertTrue(slots.last().let { it.x + it.width } <= width - sizes.minEdge, "$slots")
        assertTrue(slots.zipWithNext { a, b -> b.x - (a.x + a.width) }.all { it >= sizes.minGap - 1 }, "$slots")
    }

    @Test
    fun `the design's sizes are kept where they fit`() {
        listOf(320 to three, 360 to three, 390 to three, 360 to four, 390 to four).forEach { (width, labels) ->
            val fit = fit(width, labels)
            assertEquals(listOf(20, 16, 20), listOf(fit.edge, fit.pillStart, fit.pillEnd), "$width with ${labels.size}")
            assertEquals(labels, fit.labels)
        }
        val slots = fit(390, three).slots(selected(1, 3))
        assertEquals(listOf(BottomBarSlot(20, 48), BottomBarSlot(121, 148), BottomBarSlot(322, 48)), slots)
    }

    @Test
    fun `four parts with Collections selected fit on 320 dp without shortening the name`() {
        val fit = fit(320, four)
        assertEquals(four, fit.labels)
        assertInside(320, fit, selected(2, 4))
        assertTrue(fit.edge < sizes.edge)
        assertEquals(listOf(16, 20), listOf(fit.pillStart, fit.pillEnd))
    }

    @Test
    fun `the sides of the bar shrink first and then the pill and then the name`() {
        val longer = fit(320, listOf(43, 51, 90, 60))
        assertEquals(sizes.minEdge, longer.edge)
        assertTrue(longer.pillStart + longer.pillEnd in 24..35)
        assertEquals(90, longer.labels[2])

        val tooLong = fit(320, listOf(43, 51, 140, 60))
        assertEquals(listOf(8, 12, 12), listOf(tooLong.edge, tooLong.pillStart, tooLong.pillEnd))
        assertEquals(94, tooLong.labels[2])
        assertInside(320, tooLong, selected(2, 4))
    }

    @Test
    fun `the first and the last part stay at the edges whichever is selected`() {
        val fit = fit(320, four)
        val all = four.indices.map { fit.slots(selected(it, 4)) }
        assertEquals(setOf(fit.edge), all.map { it.first().x }.toSet())
        assertEquals(setOf(320 - fit.edge), all.map { slots -> slots.last().let { it.x + it.width } }.toSet())
    }

    @Test
    fun `on a wide screen the parts stay together in the middle`() {
        val slots = fit(840, three).slots(selected(0, 3))
        assertEquals(180, slots.first().x)
        assertEquals(660, slots.last().let { it.x + it.width })
    }

    @Test
    fun `nothing leaves the screen while several parts change`() {
        val steps = listOf(0f, 0.3f, 0.7f, 1f)
        for (width in listOf(320, 360, 840)) {
            for (a in steps) {
                for (b in steps) {
                    for (c in steps) {
                        assertInside(width, fit(width, four), listOf(a, b, c, 1 - a))
                        assertInside(width, fit(width, listOf(80, 90, 170, 110)), listOf(c, b, a, 1f))
                    }
                }
            }
        }
    }

    @Test
    fun `the icon is in the middle of a circle and moves to the start of the pill`() {
        val fit = fit(390, three)
        assertEquals(13, fit.iconStart(0f))
        assertEquals(16, fit.iconStart(1f))
    }

    @Test
    fun `one part and none do not fail`() {
        assertEquals(listOf(BottomBarSlot(20, 48)), fit(360, listOf(51)).slots(listOf(0f)))
        assertEquals(emptyList(), fit(360, emptyList()).slots(emptyList()))
    }
}
