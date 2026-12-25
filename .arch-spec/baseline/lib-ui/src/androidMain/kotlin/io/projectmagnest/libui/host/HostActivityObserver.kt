package io.projectmagnest.libui.host

import androidx.lifecycle.DefaultLifecycleObserver

/**
 * An optional module's hook into the single activity's lifecycle (e.g. a hardware driver that must claim a
 * device while the app is in front and release it on pause). The host registers every contributed observer on its
 * `MainActivity` lifecycle; contributed with `@ContributesIntoSet` like [HostExtension].
 *
 * Android only, because only Android has an activity: a shared module that needs "is the app in front" uses
 * `AppForegroundWatch`. And the activity lifecycle, not `ProcessLifecycleOwner`: the process owner delays `ON_STOP`,
 * which is too late for anything that holds a shared resource.
 */
interface HostActivityObserver : DefaultLifecycleObserver
