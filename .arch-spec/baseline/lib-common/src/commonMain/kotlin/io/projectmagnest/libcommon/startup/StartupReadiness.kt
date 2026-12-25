package io.projectmagnest.libcommon.startup

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * "May the first real screen be shown?", asked by a launch screen before it re-roots to that screen.
 *
 * It is only a signal: nothing in the host waits for it, so an app without a launch screen starts at once, and an entry
 * point that skips the launch screen is not held up. How long to wait at most belongs to the launch screen.
 *
 * After process death the system may restore a later screen directly, without the launch screen. So this signal saves a
 * flash of half-loaded content; it never replaces a screen's own loading state.
 */
@Inject
@SingleIn(AppScope::class)
class StartupReadiness internal constructor(private val tasks: Set<StartupTask>) {

    /** Returns when every [StartupTask] is ready; they are awaited in parallel. */
    suspend fun await() = coroutineScope {
        tasks.forEach { task -> launch { task.awaitReady() } }
    }
}
