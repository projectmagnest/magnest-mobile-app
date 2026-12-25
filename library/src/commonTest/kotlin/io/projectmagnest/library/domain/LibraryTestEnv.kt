package io.projectmagnest.library.domain

import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.files.KeptImages
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.library.domain.network.LibraryService
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import kotlin.time.Instant

internal val Alex = LibraryOwner("key/1", "alex")
internal val Bea = LibraryOwner("key/1", "bea")

/** Image 0 is the newest. */
internal fun image(number: Int) = LibraryImage("i$number", 400, 300, Instant.fromEpochSeconds(1_000_000L - number), title = "Title $number")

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
    override suspend fun clear() {
        cleared++
    }
}

/** A server with [total] images. The cursor is the number of the next image. */
internal class FakeLibraryService(var total: Int) : LibraryService {
    var failsAt: String? = NEVER
    val cursors = mutableListOf<String?>()
    override suspend fun page(cursor: String?, size: Int): LibraryPageResult {
        cursors += cursor
        if (cursor == failsAt) return LibraryPageResult.Unavailable
        val from = cursor?.toInt() ?: 0
        val to = minOf(from + size, total)
        return LibraryPageResult.Loaded((from until to).map(::image), if (to < total) "$to" else null)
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

internal class FakeServerManager : ServerManager {
    override val connection = MutableStateFlow<ServerConnection>(ServerConnection.Checking)
    override val addresses = MutableStateFlow(emptyList<ServerAddress>())
    var tries = 0
    override suspend fun connect(address: ServerAddress, identityKey: String) = Unit
    override suspend fun add(address: ServerAddress, identityKey: String) = true
    override suspend fun remove(address: ServerAddress) = Unit
    override suspend fun move(address: ServerAddress, by: Int) = Unit
    override suspend fun forget() = Unit
    override fun tryAgain() {
        tries++
    }
}

internal fun LibraryOwner.signedIn() = AuthState.Authenticated(serverId, userId)

internal fun LibraryOwner.ended() = AuthState.Unauthenticated(serverId, AuthState.Reason.SESSION_REVOKED, userId = userId)

internal fun LibraryOwner.signedOut() = AuthState.Unauthenticated(serverId, AuthState.Reason.SIGNED_OUT)
