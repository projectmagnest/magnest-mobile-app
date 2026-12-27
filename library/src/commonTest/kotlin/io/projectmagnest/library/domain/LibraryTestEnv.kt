package io.projectmagnest.library.domain

import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.files.KeptImages
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.content.ImageGrid
import io.projectmagnest.content.ImageLists
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.ListPageResult
import io.projectmagnest.content.ServerImage
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import kotlin.test.assertEquals
import kotlin.time.Instant

internal val Alex = SessionOwner("key/1", "alex")
internal val Bea = SessionOwner("key/1", "bea")

/** Image 0 is the newest. */
internal fun image(number: Int) = ServerImage("i$number", 400, 300, Instant.fromEpochSeconds(1_000_000L - number), title = "Title $number")

internal class FakeLocalFiles : LocalFiles {
    val files = mutableMapOf<String, String>()
    override suspend fun read(folder: String, name: String) = files["$folder/$name"]
    override suspend fun write(folder: String, name: String, text: String) {
        files["$folder/$name"] = text
    }
    override suspend fun delete(folder: String, name: String) {
        files.remove("$folder/$name")
    }
    override suspend fun names(folder: String) = files.keys.filter { it.startsWith("$folder/") }.map { it.removePrefix("$folder/") }
}

internal class FakeKeptImages : KeptImages {
    var kept = emptyList<String>()
    var cleared = 0
    override suspend fun keep(urls: List<String>) {
        kept = urls
    }
    val removed = mutableListOf<String>()
    override suspend fun remove(urls: List<String>) {
        removed += urls
    }
    override suspend fun clear() {
        cleared++
    }
}

/** A server with [total] images. The cursor is the number of the next image. */
internal class FakeImageLists(var total: Int) : ImageLists {
    var failsAt: String? = NEVER
    val cursors = mutableListOf<String?>()
    override suspend fun page(grid: ImageGrid, cursor: String?, size: Int): ListPageResult<ServerImage> {
        assertEquals(ImageGrid.Library, grid)
        cursors += cursor
        if (cursor == failsAt) return ListPageResult.Failed(ListFailure.Unavailable)
        val from = cursor?.toInt() ?: 0
        val to = minOf(from + size, total)
        return ListPageResult.Loaded((from until to).map(::image), if (to < total) "$to" else null)
    }

    companion object {
        const val NEVER = "never"
    }
}

internal class FakeAuth(state: AuthState = AuthState.Initializing) : AuthManager {
    override val authState = MutableStateFlow(state)
    override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) = Unit
    override suspend fun signOut() = Unit
    override suspend fun forget(serverId: String) = Unit
}

internal class FakeServers(server: Server? = Server("http://192.168.1.20/", id = "key/1")) : ServerProvider {
    override val current = MutableStateFlow(server)
}

internal fun SessionOwner.signedIn() = AuthState.Authenticated(serverId, userId)

internal fun SessionOwner.ended() = AuthState.Unauthenticated(serverId, AuthState.Reason.SESSION_REVOKED, userId = userId)

internal fun SessionOwner.signedOut() = AuthState.Unauthenticated(serverId, AuthState.Reason.SIGNED_OUT)
