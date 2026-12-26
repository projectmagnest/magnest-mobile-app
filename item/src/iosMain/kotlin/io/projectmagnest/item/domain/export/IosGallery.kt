package io.projectmagnest.item.domain.export

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.files.Path

/** Not on iOS yet: nothing is saved, and the user is told so. */
@Inject
@ContributesBinding(AppScope::class)
class IosGallery internal constructor() : PhoneGallery {
    override suspend fun save(file: Path, fileName: String, mimeType: String): Boolean = false
}
