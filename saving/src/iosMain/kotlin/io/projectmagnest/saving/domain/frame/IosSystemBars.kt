package io.projectmagnest.saving.domain.frame

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

/** The app cannot save images on iOS yet. */
@Inject
@ContributesBinding(AppScope::class)
class IosSystemBars internal constructor() : SystemBars {
    override fun of(width: Int, height: Int): BarHeights? = null
}
