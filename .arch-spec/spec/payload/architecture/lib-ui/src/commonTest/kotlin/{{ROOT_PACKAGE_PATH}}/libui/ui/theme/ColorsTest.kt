package {{ROOT_PACKAGE}}.libui.ui.theme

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
        val light = light{{THEME_PREFIX}}Colors()
        val dark = dark{{THEME_PREFIX}}Colors()

        assertTrue(light.isLight)
        assertFalse(dark.isLight)
        assertEquals(light.primary, dark.primary)
        assertNotEquals(light.surface, dark.surface)
    }

    @Test
    fun `no role is left unspecified`() {
        // The data class's own toString lists every role; common code has no reflection over properties.
        val role = Regex("""(\w+)=(Color\([^)]*\))""")
        listOf(light{{THEME_PREFIX}}Colors(), dark{{THEME_PREFIX}}Colors()).forEach { colors ->
            val roles = role.findAll(colors.toString()).associate { it.groupValues[1] to it.groupValues[2] }
            assertTrue(roles.size > 30, "expected every role in $colors")
            assertEquals(emptySet(), roles.filterValues { it == Color.Unspecified.toString() }.keys)
        }
    }
}
