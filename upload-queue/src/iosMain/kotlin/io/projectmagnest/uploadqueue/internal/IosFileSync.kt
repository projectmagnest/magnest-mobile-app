package io.projectmagnest.uploadqueue.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.files.Path

/** Nothing is saved on iOS yet. */
@Inject
@ContributesBinding(AppScope::class)
class IosFileSync internal constructor() : FileSync {
    override fun sync(path: Path) = Unit
}
