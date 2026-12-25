package io.projectmagnest.libui.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RootNavigationTest {

    @Test
    fun `re-rooting removes the whole graph and opens the screen once`() {
        val options = rootNavOptions(graphId = 7)

        assertEquals(7, options.popUpToId)
        assertTrue(options.isPopUpToInclusive())
        assertTrue(options.shouldLaunchSingleTop())
    }
}
