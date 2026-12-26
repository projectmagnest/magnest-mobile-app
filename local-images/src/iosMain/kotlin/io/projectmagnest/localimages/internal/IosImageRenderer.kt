package io.projectmagnest.localimages.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.files.Path
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.ImageRenderer

/** The app cannot save images on iOS yet: it draws none. */
@Inject
@ContributesBinding(AppScope::class)
class IosImageRenderer internal constructor() : ImageRenderer {
    override suspend fun thumbnail(source: Path, target: Path, side: Int): Boolean = false
    override suspend fun toJpeg(source: Path, target: Path): Boolean = false
    override suspend fun crop(source: Path, target: Path, crop: CropRect): Boolean = false
}
