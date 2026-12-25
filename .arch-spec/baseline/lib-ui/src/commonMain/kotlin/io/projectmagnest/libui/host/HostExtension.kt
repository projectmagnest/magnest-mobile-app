package io.projectmagnest.libui.host

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController

/**
 * A capability an **optional** module adds to the app host without the host knowing the module.
 *
 * The host (`AppNavHost` in `:shared`) receives every extension as a `Set<HostExtension>` from the dependency graph,
 * which is allowed to be empty, and nests them around its content. A module contributes one with
 * `@ContributesIntoSet(AppScope::class)` on the implementing class, so installing or removing it never edits Core
 * code. Typical uses: a host-level banner (connectivity), navigation on session end (auth), a global notice.
 *
 * Extensions are composed **outside** the screen banner host and inside the chrome controllers'
 * `CompositionLocalProvider`, so they can read `LocalAppSnackbarController` & co. and draw above screen
 * banners. A lower [order] wraps further out (= higher on screen and in priority).
 */
interface HostExtension {

    /** Nesting order: lower = outer. Leave gaps (10, 20, …) so later modules can slot in between. */
    val order: Int get() = 100

    /** Wraps the host content. Must call [content] exactly once. */
    @Composable
    fun Wrap(navController: NavHostController, content: @Composable () -> Unit)
}
