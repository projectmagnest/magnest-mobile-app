package io.projectmagnest.localimages.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.files.Path

/** The app cannot save images on iOS yet: it reads none. */
@Inject
@ContributesBinding(AppScope::class)
class IosSizeReader internal constructor() : SizeReader {
    override fun read(file: Path): Pair<Int, Int>? = null
}
