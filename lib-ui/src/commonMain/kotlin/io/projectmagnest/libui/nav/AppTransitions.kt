package io.projectmagnest.libui.nav

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.navigation.NavBackStackEntry
import androidx.navigationevent.NavigationEvent

/**
 * The app's screen transitions — native navigation-compose, no extra library. The host sets all six on its `NavHost`, so
 * every destination moves the same way without naming them.
 *
 * The two `predictivePop…` ones play while the user **drags** back: the iOS edge swipe and Android's predictive back
 * gesture. The library moves them with the finger instead of a clock, so they must be linear (an eased curve runs ahead
 * of the finger) and follow the edge the swipe started from. A destination that overrides the pop transitions MUST keep
 * the dragged ones a plain horizontal slide, or the swipe back stops looking like one on iOS.
 */
object AppTransitions {

    private const val DURATION_MS = 300
    private const val PART_DURATION_MS = 150

    /** Between the main parts of the app, which lie side by side: nothing is opened or closed, so nothing slides. */
    val partEnter: EnterTransition = fadeIn(tween(PART_DURATION_MS))
    val partExit: ExitTransition = fadeOut(tween(PART_DURATION_MS))

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideIntoContainer(SlideDirection.Start, tween(DURATION_MS))
    }

    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutOfContainer(SlideDirection.Start, tween(DURATION_MS))
    }

    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideIntoContainer(SlideDirection.End, tween(DURATION_MS))
    }

    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutOfContainer(SlideDirection.End, tween(DURATION_MS))
    }

    val predictivePopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = { edge ->
        slideIntoContainer(dragDirection(edge), tween(DURATION_MS, easing = LinearEasing))
    }

    val predictivePopExit: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = { edge ->
        slideOutOfContainer(dragDirection(edge), tween(DURATION_MS, easing = LinearEasing))
    }

    /** Physical left/right, not start/end: the finger moves the same way in a right-to-left language. */
    internal fun dragDirection(edge: Int): SlideDirection =
        if (edge == NavigationEvent.EDGE_RIGHT) SlideDirection.Left else SlideDirection.Right
}
