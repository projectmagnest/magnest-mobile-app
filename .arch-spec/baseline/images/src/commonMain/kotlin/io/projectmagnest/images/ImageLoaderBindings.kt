package io.projectmagnest.images

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.ktor3.KtorNetworkFetcherFactory
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.network.ServerHttpClientFactory
import io.projectmagnest.network.server.ServerProvider

/**
 * The app's one Coil [ImageLoader]: one memory cache, one disk cache, one configuration.
 *
 * It fetches through its own client of [ServerHttpClientFactory], so an image on the current server is requested with the user's
 * credentials and an image from anywhere else, a redirect included, without them (IMG-04). The client has no `ApiObserver`: an
 * image that is refused shows its placeholder, it does not end the session.
 */
@BindingContainer
@ContributesTo(AppScope::class)
object ImageLoaderBindings {

    @Provides
    @SingleIn(AppScope::class)
    fun provideImageLoader(context: PlatformContext, clients: ServerHttpClientFactory, servers: ServerProvider): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(ServerImageKeys(servers))
                add(KtorNetworkFetcherFactory(httpClient = { clients.create(where = "Http-Images") }))
            }
            .build()
}
