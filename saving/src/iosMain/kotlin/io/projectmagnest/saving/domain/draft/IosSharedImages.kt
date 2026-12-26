package io.projectmagnest.saving.domain.draft

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

/** Nothing can be shared to the app on iOS yet. */
@Inject
@ContributesBinding(AppScope::class)
class IosSharedImages internal constructor() : SharedImages {
    override fun open(address: String): SharedImage? = null
}
