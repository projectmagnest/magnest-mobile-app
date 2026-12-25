package io.projectmagnest.libcommon.lifecycle

import kotlinx.coroutines.flow.StateFlow

/**
 * Is the **app** (not one screen) in front of the user right now?
 *
 * The single answer every background job asks before doing periodic work: polling from a phone in a pocket
 * wastes battery and data, and the system throttles it anyway. A flip back to `true` is a job's cue to
 * refresh immediately instead of waiting out its interval.
 *
 * An interface so jobs are tested against a fake, and because each platform answers in its own way
 * (`AndroidAppForegroundWatch`, `IosAppForegroundWatch`).
 */
interface AppForegroundWatch {
    val isForeground: StateFlow<Boolean>
}
