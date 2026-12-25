package io.projectmagnest.libui.ui.theme

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemeModeTest {

    @Test
    fun `a single-theme app ignores the system setting`() {
        listOf(true, false).forEach { systemInDark ->
            assertFalse(MagnestThemeMode.LightOnly.isDark(systemInDark))
            assertTrue(MagnestThemeMode.DarkOnly.isDark(systemInDark))
        }
    }

    @Test
    fun `an app with both themes follows the system setting`() {
        assertTrue(MagnestThemeMode.LightDark.isDark(systemInDark = true))
        assertFalse(MagnestThemeMode.LightDark.isDark(systemInDark = false))
    }

    @Test
    fun `install answers map to modes and a typo fails`() {
        assertEquals(MagnestThemeMode.LightOnly, MagnestThemeMode.parse("light-only"))
        assertEquals(MagnestThemeMode.DarkOnly, MagnestThemeMode.parse("dark-only"))
        assertEquals(MagnestThemeMode.LightDark, MagnestThemeMode.parse("light-dark"))
        assertFailsWith<IllegalStateException> { MagnestThemeMode.parse("dark") }
    }
}
