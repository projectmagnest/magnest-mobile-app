package io.projectmagnest.auth.support

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.SessionRevoker
import io.projectmagnest.auth.internal.DefaultAuthManager
import io.projectmagnest.auth.store.SecureStore
import io.projectmagnest.auth.store.SessionStore
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider

val HOME = Server("https://home.example.test/", id = "home")
val WORK = Server("https://work.example.test/", id = "work")

class FakeServerProvider(server: Server? = HOME) : ServerProvider {
    override val current = MutableStateFlow(server)
}

/** The "disk". Kept by a test that restarts the app. [gate] holds reads back to test what happens before the session is known. */
class InMemorySecureStore : SecureStore {
    val entries = mutableMapOf<String, String>()
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun read(key: String): String? {
        gate?.await()
        return entries[key]
    }

    override suspend fun write(key: String, value: String) {
        entries[key] = value
    }

    override suspend fun delete(key: String) {
        entries.remove(key)
    }
}

/** One start of the app over [disk]: create a second one to restart it. */
class AuthTestEnv(
    scope: CoroutineScope,
    val disk: InMemorySecureStore = InMemorySecureStore(),
    val servers: FakeServerProvider = FakeServerProvider(),
    revoker: SessionRevoker? = null,
) {
    val auth = DefaultAuthManager(servers, SessionStore(disk, Json), { setOfNotNull(revoker) }, scope).also { it.start() }
}
