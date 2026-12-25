package io.projectmagnest.connectivity.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import io.projectmagnest.connectivity.NetworkStateWatch
import io.projectmagnest.connectivity.di.ConnectivityScope
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import io.projectmagnest.libcommon.startup.StartupTask

/**
 * Asks again when the user comes back to the app. While it was in the background the system may have paused it, and a server that
 * went down or came back is no link change, so the last answer can be hours old.
 *
 * As a [StartupTask] it also creates the watch at app start, so the state is known before the first screen needs it.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class ForegroundReprobe internal constructor(
    private val watch: NetworkStateWatch,
    private val foreground: AppForegroundWatch,
    @param:ConnectivityScope private val scope: CoroutineScope,
) : StartupTask {

    override fun start() {
        // The first value is the start itself, which the watch probes anyway.
        scope.launch { foreground.isForeground.filter { it }.drop(1).collect { watch.flush() } }
    }
}
