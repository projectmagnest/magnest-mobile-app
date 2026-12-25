package {{ROOT_PACKAGE}}.libui.ui.theme

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemeModeTest {

    @Test
    fun `a single-theme app ignores the system setting`() {
        listOf(true, false).forEach { systemInDark ->
            assertFalse({{THEME_PREFIX}}ThemeMode.LightOnly.isDark(systemInDark))
            assertTrue({{THEME_PREFIX}}ThemeMode.DarkOnly.isDark(systemInDark))
        }
    }

    @Test
    fun `an app with both themes follows the system setting`() {
        assertTrue({{THEME_PREFIX}}ThemeMode.LightDark.isDark(systemInDark = true))
        assertFalse({{THEME_PREFIX}}ThemeMode.LightDark.isDark(systemInDark = false))
    }

    @Test
    fun `install answers map to modes and a typo fails`() {
        assertEquals({{THEME_PREFIX}}ThemeMode.LightOnly, {{THEME_PREFIX}}ThemeMode.parse("light-only"))
        assertEquals({{THEME_PREFIX}}ThemeMode.DarkOnly, {{THEME_PREFIX}}ThemeMode.parse("dark-only"))
        assertEquals({{THEME_PREFIX}}ThemeMode.LightDark, {{THEME_PREFIX}}ThemeMode.parse("light-dark"))
        assertFailsWith<IllegalStateException> { {{THEME_PREFIX}}ThemeMode.parse("dark") }
    }
}
