package io.projectmagnest.content.internal

import io.projectmagnest.auth.AuthState
import io.projectmagnest.content.ContentChanges
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.owner
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ServerContact
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.ApiVersion
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.server.ServerVersion
import io.projectmagnest.uploadqueue.UploadQueue
import io.projectmagnest.uploadqueue.UploadState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

@Inject
@ContributesBinding(AppScope::class)
class DefaultContentSession internal constructor(
    private val server: ServerManager,
    servers: ServerProvider,
    auth: AuthManager,
    private val uploads: UploadQueue,
    private val foreground: AppForegroundWatch,
    changes: ContentChanges,
    version: ServerVersion,
) : ContentSession {

    override val source: Flow<ContentSource?> = combine(auth.authState, servers.current) { session, server ->
        // Between two servers the session may still be the old one's.
        val owner = session.owner?.takeIf { it.serverId == server?.id }
        if (owner == null || server == null) null else ContentSource(owner, server.baseUrl)
    }.distinctUntilChanged()

    /** Uploads of the phone that arrived since the last time, once nothing more is on its way: a batch reloads the grids once. */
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

    /** This phone changed something. */
    private val edits: Flow<Unit> = changes.state.map { it.times }.distinctUntilChanged().drop(1).map { }

    override val contact: Flow<ServerContact> = flow {
        var last = ServerContact()
        merge(
            server.connection,
            // `null`: the same server, but worth another look.
            merge(arrivals, returns, edits).map { null },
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

    override val canEdit: Flow<Boolean> =
        combine(auth.authState, contact) { session, contact ->
            session is AuthState.Authenticated && contact.times > 0 && !contact.isLost
        }.distinctUntilChanged()

    override val knowsSections: Flow<Boolean> = version.api.map { it != null && it >= ApiWithSections }.distinctUntilChanged()

    override fun findServer() {
        if (server.connection.value is ServerConnection.Unreachable) server.tryAgain()
    }

    private companion object {
        val ApiWithSections = ApiVersion(1, 5)
    }
}
