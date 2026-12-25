package io.projectmagnest.library.domain.kept

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.files.FileUrlResolver
import io.projectmagnest.files.KeptImages
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.library.domain.LibraryImage
import io.projectmagnest.library.domain.LibraryOwner
import io.projectmagnest.library.domain.LibraryPageResult
import io.projectmagnest.library.domain.di.LibraryScope
import io.projectmagnest.library.domain.libraryOwner
import io.projectmagnest.library.domain.network.LibraryService
import io.projectmagnest.library.domain.previewUrl

/**
 * Keeps the newest [MAX_IMAGES] images of the library on the phone (MOB-LIB-13), and nothing of anybody else: as soon as the owner
 * changes, what belongs to another one is deleted. A session that ended on its own still has its owner; after a sign-out there is none.
 *
 * A [StartupTask], so a library is also deleted when no screen shows it.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class LibraryKeeper internal constructor(
    private val auth: AuthManager,
    private val service: LibraryService,
    private val kept: KeptLibrary,
    private val images: KeptImages,
    private val files: FileUrlResolver,
    @param:LibraryScope private val scope: CoroutineScope,
) : StartupTask {

    private val logTag = logTag()
    private val renewals = MutableStateFlow(0)

    override fun start() {
        scope.launch {
            auth.authState
                .filter { it != AuthState.Initializing }
                .map { it.libraryOwner() }
                .distinctUntilChanged()
                // Cancels a renewal for the previous owner before anything of theirs is deleted.
                .collectLatest { owner ->
                    if (kept.deleteAllBut(owner)) {
                        Reporter.debug("the kept library of another owner was deleted", where = logTag)
                        images.clear()
                    }
                    if (owner != null) renewals.collectLatest { if (it > 0) renewFor(owner) }
                }
        }
    }

    /** The server answers: a good moment to bring what is kept up to date. */
    internal fun renew() = renewals.update { it + 1 }

    private suspend fun renewFor(owner: LibraryOwner) {
        val newest = mutableListOf<LibraryImage>()
        var cursor: String? = null
        do {
            val page = service.page(cursor, PAGE_SIZE) as? LibraryPageResult.Loaded ?: return
            newest += page.images
            // The first time, something is better than nothing. Later, a complete older list is better than a short new one.
            if (cursor == null && kept.isEmpty(owner)) kept.write(owner, newest.toList())
            cursor = page.next?.takeIf { it != cursor && page.images.isNotEmpty() }
        } while (cursor != null && newest.size < MAX_IMAGES)
        val complete = newest.distinctBy { it.id }.take(MAX_IMAGES)
        kept.write(owner, complete)
        images.keep(complete.mapNotNull { files.previewUrl(it.id) })
    }

    internal companion object {
        const val MAX_IMAGES = 300

        /** The most the server gives at once. */
        const val PAGE_SIZE = 100
    }
}
