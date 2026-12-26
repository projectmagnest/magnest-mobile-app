package io.projectmagnest.files.local

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.io.files.Path

@Inject
@ContributesBinding(AppScope::class)
class AndroidCacheFolder internal constructor(private val context: Context) : CacheFolder {
    override val path: Path get() = Path(context.cacheDir.path)
}
