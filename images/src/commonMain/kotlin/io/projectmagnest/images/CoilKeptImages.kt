package io.projectmagnest.images

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.BlackholeDecoder
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import io.projectmagnest.files.KeptImages
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.network.server.ServerProvider

/** Keeps images in the disk cache of the app's one loader, so an image is loaded once, whether a screen or this class asked first. */
@Inject
@ContributesBinding(AppScope::class)
class CoilKeptImages internal constructor(
    private val loader: () -> ImageLoader,
    private val context: PlatformContext,
    private val servers: ServerProvider,
    private val dispatchers: DispatcherProvider,
) : KeptImages {

    private val logTag = logTag()

    override suspend fun keep(urls: List<String>) = withContext(dispatchers.io) {
        val missing = urls.filterNot(::isKept)
        for (group in missing.chunked(PARALLEL)) {
            val loaded = coroutineScope { group.map { url -> async { load(url) } }.awaitAll() }
            if (loaded.none { it }) {
                // One bad image is possible, a whole group means the server is gone. The next refresh goes on from here.
                Reporter.debug("keeping images stopped: none of a group could be loaded", where = logTag)
                break
            }
        }
    }

    override suspend fun remove(urls: List<String>) = withContext(dispatchers.io) {
        val keys = urls.mapTo(HashSet(), ::keyOf)
        keys.forEach { loader().diskCache?.remove(it) }
        loader().memoryCache?.let { memory -> memory.keys.filter { it.key in keys }.forEach(memory::remove) }
        Unit
    }

    override suspend fun clear() = withContext(dispatchers.io) {
        loader().memoryCache?.clear()
        loader().diskCache?.clear()
        Unit
    }

    /** Opening it also marks it as used, so the images of the current library are the last ones to be removed. */
    private fun isKept(url: String): Boolean = loader().diskCache?.openSnapshot(keyOf(url))?.use { true } ?: false

    private fun keyOf(url: String) = servers.current.value?.let { imageKey(it, url) } ?: url

    /** To the disk only: nothing is decoded. */
    @OptIn(ExperimentalCoilApi::class)
    private suspend fun load(url: String): Boolean {
        val request = ImageRequest.Builder(context)
            .data(url)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .decoderFactory(BlackholeDecoder.Factory())
            .build()
        return loader().execute(request) !is ErrorResult
    }

    private companion object {
        const val PARALLEL = 4
    }
}
