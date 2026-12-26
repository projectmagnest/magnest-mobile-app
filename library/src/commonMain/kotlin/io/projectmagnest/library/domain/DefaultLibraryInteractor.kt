package io.projectmagnest.library.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.files.FileUrlResolver
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import io.projectmagnest.library.domain.kept.KeptLibrary
import io.projectmagnest.library.domain.kept.LibraryKeeper
import io.projectmagnest.library.domain.network.LibraryService
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.uploadqueue.UploadQueue
import io.projectmagnest.uploadqueue.UploadState

@Inject
@ContributesBinding(AppScope::class)
class DefaultLibraryInteractor internal constructor(
    private val service: LibraryService,
    private val keptLibrary: KeptLibrary,
    private val keeper: LibraryKeeper,
    private val files: FileUrlResolver,
    private val server: ServerManager,
    servers: ServerProvider,
    auth: AuthManager,
    private val uploads: UploadQueue,
    private val foreground: AppForegroundWatch,
) : LibraryInteractor {

    override val source: Flow<LibrarySource?> = combine(auth.authState, servers.current) { session, server ->
        // Between two servers the session may still be the old one's.
        val owner = session.libraryOwner()?.takeIf { it.serverId == server?.id }
        if (owner == null || server == null) null else LibrarySource(owner, server.baseUrl)
    }.distinctUntilChanged()

    override val openUploads: Flow<Int> =
        uploads.uploads.map { queue -> queue.count { it.state !is UploadState.Finished } }.distinctUntilChanged()

    /** Uploads of the phone that arrived since the last time, once nothing more is on its way: a batch reloads the grid once. */
    private val arrivals: Flow<Unit> = flow {
        var known: Set<String>? = null
        uploads.uploads.collect { queue ->
            val finished = queue.filter { it.state is UploadState.Finished }.map { it.id }.toSet()
            val before = known
            if (before == null) {
                known = finished
            } else if (queue.none { it.state.isWaiting } && finished != before) {
                known = finished
                if (!before.containsAll(finished)) emit(Unit)
            }
        }
    }

    /** The app is in front of the user again: another device may have saved something. */
    private val returns: Flow<Unit> = foreground.isForeground.drop(1).filter { it }.map { }

    override val contact: Flow<ServerContact> = flow {
        var last = ServerContact()
        merge(
            server.connection,
            // `null`: the same server, but worth another look.
            merge(arrivals, returns).map { null },
        ).collect { connection ->
            last = when (connection) {
                is ServerConnection.Connected -> ServerContact(last.times + 1)
                is ServerConnection.Unreachable -> last.copy(isLost = true)
                null -> if (last.isLost || last.times == 0) last else ServerContact(last.times + 1)
                else -> last
            }
            emit(last)
        }
    }.distinctUntilChanged()

    override fun findServer() {
        if (server.connection.value is ServerConnection.Unreachable) server.tryAgain()
    }

    override fun kept(owner: LibraryOwner): Flow<List<LibraryImage>> = keptLibrary.images(owner)

    override suspend fun loadPage(cursor: String?, size: Int): LibraryPageResult {
        val result = service.page(cursor, size)
        if (cursor == null && result is LibraryPageResult.Loaded) keeper.renew()
        return result
    }

    override fun previewUrl(imageId: String): String? = files.previewUrl(imageId)
}

/** 400 pixels wide, a still image also for a moving one. */
internal fun FileUrlResolver.previewUrl(imageId: String): String? = fileUrl("$imageId/preview/small")

/** The owner of what is on screen and on the phone. An explicit sign-out leaves none. */
internal fun AuthState.libraryOwner(): LibraryOwner? = when (this) {
    AuthState.Initializing -> null
    is AuthState.Authenticated -> LibraryOwner(serverId, userId.orEmpty())
    is AuthState.Unauthenticated -> serverId?.takeIf { isEnded }?.let { LibraryOwner(it, userId.orEmpty()) }
}
