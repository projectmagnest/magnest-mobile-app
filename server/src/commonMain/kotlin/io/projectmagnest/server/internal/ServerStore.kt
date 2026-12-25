package io.projectmagnest.server.internal

import dev.zacsweers.metro.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.store.SecureStore
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.server.ServerAddress

/** The server as it is kept on the phone: encrypted and never in a backup, like the token. */
internal data class StoredServer(val identityKey: String, val addresses: List<ServerAddress>)

@Inject
class ServerStore internal constructor(private val store: SecureStore, private val json: Json) {

    @Serializable
    private data class Entry(val identityKey: String, val addresses: List<String>)

    private val logTag = logTag()

    internal suspend fun read(): StoredServer? {
        val entry = store.read(KEY)?.let { text ->
            try {
                json.decodeFromString<Entry>(text)
            } catch (_: SerializationException) {
                Reporter.warn("the stored server is unreadable; the app starts without one", where = logTag)
                null
            }
        } ?: return null
        return entry.addresses.mapNotNull(ServerAddress::ofBaseUrl).takeIf { it.isNotEmpty() }?.let { StoredServer(entry.identityKey, it) }
    }

    internal suspend fun write(server: StoredServer) =
        store.write(KEY, json.encodeToString(Entry(server.identityKey, server.addresses.map { it.baseUrl })))

    internal suspend fun delete() = store.delete(KEY)

    private companion object {
        const val KEY = "server"
    }
}
