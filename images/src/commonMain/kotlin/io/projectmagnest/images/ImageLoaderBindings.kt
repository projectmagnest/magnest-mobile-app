package io.projectmagnest.images

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import okio.Path.Companion.toPath
import io.projectmagnest.files.local.NoBackupFolder
import io.projectmagnest.network.ServerHttpClientFactory
import io.projectmagnest.network.server.ServerProvider

/**
 * The app's one Coil [ImageLoader]: one memory cache, one disk cache, one configuration.
 *
 * It fetches through its own client of [ServerHttpClientFactory], so an image on the current server is requested with the user's
 * credentials and an image from anywhere else, a redirect included, without them (IMG-04). The client has no `ApiObserver`: an
 * image that is refused shows its placeholder, it does not end the session.
 *
 * The disk cache lies in the [NoBackupFolder] and not in the system's cache folder: the images in it are what the user sees without a
 * connection ([CoilKeptImages]), and the system empties its cache folder when it needs room. Being used makes an image young again,
 * and the oldest go first, so the limit is far above what one library's previews need.
 */
@BindingContainer
@ContributesTo(AppScope::class)
object ImageLoaderBindings {

    @Provides
    @SingleIn(AppScope::class)
    fun provideImageLoader(
        context: PlatformContext,
        clients: ServerHttpClientFactory,
        servers: ServerProvider,
        folder: NoBackupFolder,
    ): ImageLoader =
        ImageLoader.Builder(context)
            .diskCache { DiskCache.Builder().directory("${folder.path}/images".toPath()).maxSizeBytes(MAX_DISK_BYTES).build() }
            .components {
                add(ServerImageKeys(servers))
                add(KtorNetworkFetcherFactory(httpClient = { clients.create(where = "Http-Images") }))
            }
            .build()

    private const val MAX_DISK_BYTES = 250L * 1024 * 1024
}
