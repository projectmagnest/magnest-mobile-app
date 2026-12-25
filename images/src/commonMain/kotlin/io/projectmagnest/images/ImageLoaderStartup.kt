package io.projectmagnest.images

import coil3.ImageLoader
import coil3.SingletonImageLoader
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import io.projectmagnest.libcommon.startup.StartupTask

/**
 * Makes the app's [ImageLoader] Coil's singleton, so a plain `AsyncImage(model = url)` anywhere uses it. Startup tasks run before
 * the first composition on both platforms, so no screen can create Coil's default loader first. The loader itself is created with
 * the first image, not at launch.
 */
@Inject
@ContributesIntoSet(AppScope::class)
class ImageLoaderStartup internal constructor(private val imageLoader: () -> ImageLoader) : StartupTask {

    override fun start() = SingletonImageLoader.setSafe { imageLoader() }
}
