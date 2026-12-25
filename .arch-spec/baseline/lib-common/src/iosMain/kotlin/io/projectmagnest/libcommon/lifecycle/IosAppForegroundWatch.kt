package io.projectmagnest.libcommon.lifecycle

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNotificationName
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import io.projectmagnest.libcommon.startup.StartupTask

/**
 * Backed by the application notifications "will enter foreground" / "did enter background", the pair that matches
 * Android's process start / stop. "Did become active" / "will resign active" would be wrong here: they also fire for a
 * phone call banner or the control centre, while the app stays visible.
 *
 * A [StartupTask], so it observes from app start. The observers are never removed: the object lives as long as the app.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<AppForegroundWatch>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class IosAppForegroundWatch internal constructor() :
    AppForegroundWatch,
    StartupTask {

    private val state = MutableStateFlow(false)
    override val isForeground: StateFlow<Boolean> = state.asStateFlow()

    override fun start() {
        observe(UIApplicationWillEnterForegroundNotification) { state.value = true }
        observe(UIApplicationDidEnterBackgroundNotification) { state.value = false }
        // The first "will enter foreground" is not sent on a cold start, so read where the app is now.
        state.value = UIApplication.sharedApplication.applicationState != UIApplicationState.UIApplicationStateBackground
    }

    private fun observe(name: NSNotificationName, action: () -> Unit) {
        NSNotificationCenter.defaultCenter.addObserverForName(
            name = name,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) { action() }
    }
}
