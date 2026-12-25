package io.projectmagnest.libui.nav

import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.navigationevent.NavigationEvent
import kotlin.test.Test
import kotlin.test.assertEquals

class AppTransitionsTest {

    @Test
    fun `the screen follows the finger away from the edge it started at`() {
        assertEquals(SlideDirection.Right, AppTransitions.dragDirection(NavigationEvent.EDGE_LEFT))
        assertEquals(SlideDirection.Left, AppTransitions.dragDirection(NavigationEvent.EDGE_RIGHT))
    }

    @Test
    fun `a back gesture without an edge moves like the usual one`() {
        assertEquals(SlideDirection.Right, AppTransitions.dragDirection(NavigationEvent.EDGE_NONE))
    }
}
