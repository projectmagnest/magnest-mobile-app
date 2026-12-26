package io.projectmagnest.uploadqueue.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

/** The app cannot save images on iOS yet: there is nothing to send. */
@Inject
@ContributesBinding(AppScope::class)
class IosBackgroundUploads internal constructor() : BackgroundUploads {
    override fun schedule(isNew: Boolean) = Unit
}
