package io.projectmagnest.library.domain.kept

import kotlinx.coroutines.flow.first
import io.projectmagnest.content.LibraryDoubt
import io.projectmagnest.content.mediumPreviewUrl
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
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
import io.projectmagnest.content.ServerImage
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.library.domain.di.LibraryScope
import io.projectmagnest.auth.owner
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ImageLists
import io.projectmagnest.content.smallPreviewUrl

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
    private val lists: ImageLists,
    private val kept: KeptLibrary,
    private val images: KeptImages,
    private val changes: ContentChanges,
    private val doubt: LibraryDoubt,
    private val files: FileUrlResolver,
    @param:LibraryScope private val scope: CoroutineScope,
) : StartupTask {

    private val logTag = logTag()
    private val renewals = MutableStateFlow(0)

    override fun start() {
        scope.launch {
            auth.authState
                .filter { it != AuthState.Initializing }
                .map { it.owner }
                .distinctUntilChanged()
                // Cancels a renewal for the previous owner before anything of theirs is deleted.
                .collectLatest { owner ->
                    doubt.deleteAllBut(owner)
                    if (kept.deleteAllBut(owner)) {
                        Reporter.debug("the kept library of another owner was deleted", where = logTag)
                        images.clear()
                    }
                    if (owner != null) follow(owner)
                }
        }
    }

    private suspend fun follow(owner: SessionOwner): Unit = coroutineScope {
        launch {
            changes.leaving.collect { gone ->
                kept.remove(owner, gone)
                images.remove(gone.flatMap { listOfNotNull(files.smallPreviewUrl(it), files.mediumPreviewUrl(it)) })
            }
        }
        renewals.collectLatest { if (it > 0) renewFor(owner) }
    }

    /** The server answers: a good moment to bring what is kept up to date. */
    internal fun renew() = renewals.update { it + 1 }

    private suspend fun renewFor(owner: SessionOwner) {
        val mark = doubt.mark()
        val newest = mutableListOf<ServerImage>()
        var cursor: String? = null
        do {
            val page = lists.page(ImageGrid.Library, cursor, PAGE_SIZE) as? ListPageResult.Loaded ?: return
            newest += page.items
            // The first time, something is better than nothing. Later, a complete older list is better than a short new one, unless it may
            // show what is hidden by now.
            if (cursor == null && (kept.isEmpty(owner) || doubt.isOpen(owner).first())) {
                kept.write(owner, newest.toList())
                doubt.settle(owner, mark)
            }
            cursor = page.next?.takeIf { it != cursor && page.items.isNotEmpty() }
        } while (cursor != null && newest.size < MAX_IMAGES)
        val complete = newest.distinctBy { it.id }.filter { it.id !in changes.state.value.gone }.take(MAX_IMAGES)
        kept.write(owner, complete)
        doubt.settle(owner, mark)
        images.keep(complete.mapNotNull { files.smallPreviewUrl(it.id) })
    }

    internal companion object {
        const val MAX_IMAGES = 300

        /** The most the server gives at once. */
        const val PAGE_SIZE = 100
    }
}
