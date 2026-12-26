package io.projectmagnest.images

import io.projectmagnest.content.isOfTrash
import coil3.request.CachePolicy
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider

/**
 * Caches an image of the current server under the server's **id** instead of its address, in memory and on disk.
 *
 * - Two servers never share an entry, even if one takes over the address of the other (KMP-04). So the caches need not be emptied
 *   at a switch, and switching back finds the images still there.
 * - A server that is reached under several addresses (at home, through a VPN) keeps one set of images.
 *
 * An image in the trash is never written to the disk.
 *
 * Other images keep Coil's own key, their URL. A key the caller has set wins.
 */
internal class ServerImageKeys(private val servers: ServerProvider) : Interceptor {

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val key = servers.current.value?.let { imageKey(it, request.data.toString()) } ?: return chain.proceed()
        val keyed = request.newBuilder()
            .memoryCacheKey(request.memoryCacheKey ?: key)
            .diskCacheKey(request.diskCacheKey ?: key)
            .diskCachePolicy(if (isOfTrash(request.data.toString())) CachePolicy.DISABLED else request.diskCachePolicy)
            .build()
        return chain.withRequest(keyed).proceed()
    }
}

/** The key for [url], or `null` when it is not below [server]'s address. The space cannot occur in a URL, so keys cannot collide. */
internal fun imageKey(server: Server, url: String): String? =
    if (url.startsWith(server.baseUrl)) "${server.id} ${url.removePrefix(server.baseUrl)}" else null
