package io.projectmagnest.collections.domain.kept

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.auth.owner
import io.projectmagnest.collections.domain.di.CollectionsScope
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the first [MAX_ENTRIES] entries on the phone (MOB-LIB-13), and nothing of anybody else: as soon as the owner changes, what
 * belongs to another one is deleted. A session that ended on its own still has its owner; after a sign-out there is none.
 *
 * A [StartupTask], so the list is also deleted when no screen shows it. The previews go with those of the library.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class CollectionsKeeper internal constructor(
    private val auth: AuthManager,
    private val kept: KeptCollections,
    private val changes: ContentChanges,
    @param:CollectionsScope private val scope: CoroutineScope,
) : StartupTask {

    private class News(val owner: SessionOwner, val entries: List<CollectionEntry>)

    private val logTag = logTag()
    private val news = MutableStateFlow<News?>(null)

    override fun start() {
        scope.launch {
            auth.authState
                .filter { it != AuthState.Initializing }
                .map { it.owner }
                .distinctUntilChanged()
                // Cancels writing for the previous owner before anything of theirs is deleted.
                .collectLatest { owner ->
                    if (kept.deleteAllBut(owner)) Reporter.debug("the kept collections of another owner were deleted", where = logTag)
                    if (owner != null) follow(owner)
                }
        }
    }

    /** An answer for the previous owner may arrive late. */
    private suspend fun follow(owner: SessionOwner): Unit = coroutineScope {
        launch {
            news.collect {
                if (it?.owner ==
                    owner
                ) {
                    kept.write(owner, it.entries.without(changes.state.value.gone).take(MAX_ENTRIES))
                }
            }
        }
        changes.leaving.collect { kept.remove(owner, it) }
    }

    internal fun keep(owner: SessionOwner, entries: List<CollectionEntry>) {
        news.value = News(owner, entries)
    }

    internal companion object {
        /** Unsorted and 100 collections. */
        const val MAX_ENTRIES = 101
    }
}
