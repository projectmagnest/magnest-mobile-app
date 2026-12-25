package io.projectmagnest.localimages.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.files.Path

/** The app cannot save images on iOS yet: it reads none. */
@Inject
@ContributesBinding(AppScope::class)
class IosScreenshotSigns internal constructor() : ScreenshotSigns {
    override fun hasCamera(file: Path) = false
    override fun isScreenSize(width: Int, height: Int) = false
    override fun appName(packageName: String): String? = null
}
