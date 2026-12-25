package io.projectmagnest.shared

import io.projectmagnest.featureapi.FeaturesHolder
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.startup.StartupTask

/**
 * Everything both apps do once at launch, in this order: logging first, so the rest can log; then the features, so the
 * first composition finds them; then the [startupTasks]. Each platform's `SharedApp` calls it right after it created the
 * graph, on the main thread.
 *
 * @param isDebug whether this is a debug build. Only the app knows: shared modules have no build type.
 */
internal fun startShared(startupTasks: Set<StartupTask>, isDebug: Boolean) {
    Reporter.setLocalLogs(enabled = isDebug)
    // A second run replaces the features instead of attaching every graph twice.
    FeaturesHolder.clear()
    registerFeatures()
    startupTasks.forEach(StartupTask::start)
}
