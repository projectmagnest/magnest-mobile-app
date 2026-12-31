package io.projectmagnest.libui.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.test.Test

class ColorsTest {

    @Test
    fun `hex answers parse into opaque colours`() {
        assertEquals(Color(0xFF3D5AFE), hexColor("#3D5AFE"))
        assertEquals(Color(0xFFFF5500), hexColor("#ff5500"))
    }

    @Test
    fun `a malformed hex fails loudly`() {
        assertFailsWith<IllegalArgumentException> { hexColor("3D5AFE") }
    }

    @Test
    fun `content on a light colour is dark and on a dark colour is white`() {
        assertEquals(Color(0xFFFFFFFF), contentColorOn(Color(0xFF1A237E)))
        assertNotEquals(Color(0xFFFFFFFF), contentColorOn(Color(0xFFFFEB3B)))
    }

    @Test
    fun `light and dark sets share role names but differ in surfaces`() {
        val light = lightMagnestColors()
        val dark = darkMagnestColors()

        assertTrue(light.isLight)
        assertFalse(dark.isLight)
        assertEquals(light.primary, dark.primary)
        assertNotEquals(light.surface, dark.surface)
    }

    @Test
    fun `no role is left unspecified`() {
        // The data class's own toString lists every role; common code has no reflection over properties.
        val role = Regex("""(\w+)=(Color\([^)]*\))""")
        listOf(lightMagnestColors(), darkMagnestColors()).forEach { colors ->
            val roles = role.findAll(colors.toString()).associate { it.groupValues[1] to it.groupValues[2] }
            assertTrue(roles.size > 30, "expected every role in $colors")
            assertEquals(emptySet(), roles.filterValues { it == Color.Unspecified.toString() }.keys)
        }
    }

    @Test
    fun `the dark set holds the values of the design tokens`() {
        val dark = darkMagnestColors()

        assertEquals(hexColor("#0B0F1A"), dark.background)
        assertEquals(hexColor("#121827"), dark.surface)
        assertEquals(hexColor("#E9EDF5"), dark.onSurface)
        assertEquals(hexColor("#2BC4D4"), dark.primary)
        assertEquals(hexColor("#04232A"), dark.onPrimary)
        assertEquals(hexColor("#FFFFFF"), dark.brandMark)
        assertEquals(Color(0x26F5B544), dark.warningContainer)
        assertEquals(hexColor("#FF7A7A"), dark.errorText)
    }
}
