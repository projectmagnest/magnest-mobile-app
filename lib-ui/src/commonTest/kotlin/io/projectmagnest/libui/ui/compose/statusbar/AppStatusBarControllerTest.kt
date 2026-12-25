package io.projectmagnest.libui.ui.compose.statusbar

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class AppStatusBarControllerTest {

    @Test
    fun `the last shown config is the one rendered until hidden`() {
        val controller = AppStatusBarController()
        val first = AppStatusBarConfig(title = "First")
        val second = AppStatusBarConfig(title = "Second")

        controller.show(first)
        controller.show(second)
        assertEquals(second, controller.config)

        controller.hide()
        assertNull(controller.config)
    }

    @Test
    fun `only a full-bleed screen covers the system bars and the next screen ends it`() {
        val controller = AppStatusBarController()
        controller.hide()
        assertFalse(controller.isFullBleed)

        controller.hide(fullBleed = true)
        assertTrue(controller.isFullBleed)
        assertNull(controller.config)

        controller.show(AppStatusBarConfig(title = "Next"))
        assertFalse(controller.isFullBleed)
    }
}
