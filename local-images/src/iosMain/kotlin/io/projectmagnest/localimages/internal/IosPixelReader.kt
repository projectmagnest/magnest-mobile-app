package io.projectmagnest.localimages.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.files.Path
import io.projectmagnest.localimages.PixelReader
import io.projectmagnest.localimages.Pixels

/** The app cannot save images on iOS yet: it reads none. */
@Inject
@ContributesBinding(AppScope::class)
class IosPixelReader internal constructor() : PixelReader {
    override suspend fun read(file: Path, side: Int): Pixels? = null
}
