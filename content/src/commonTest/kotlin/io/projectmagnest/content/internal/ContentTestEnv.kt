package io.projectmagnest.content.internal

import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import kotlinx.coroutines.flow.MutableStateFlow

internal val Alex = SessionOwner("key/1", "alex")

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

internal fun SessionOwner.signedIn() = AuthState.Authenticated(serverId, userId)

internal fun SessionOwner.ended() = AuthState.Unauthenticated(serverId, AuthState.Reason.SESSION_REVOKED, userId = userId)

internal fun SessionOwner.signedOut() = AuthState.Unauthenticated(serverId, AuthState.Reason.SIGNED_OUT)

internal class FakeLocalFiles : LocalFiles {
    val texts = mutableMapOf<Pair<String, String>, String>()
    override suspend fun read(folder: String, name: String) = texts[folder to name]
    override suspend fun write(folder: String, name: String, text: String) {
        texts[folder to name] = text
    }
    override suspend fun delete(folder: String, name: String) {
        texts -= folder to name
    }
    override suspend fun names(folder: String) = texts.keys.filter { it.first == folder }.map { it.second }
}
