package io.projectmagnest.auth.store

import dev.zacsweers.metro.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionEndReason
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag

/**
 * What is kept for one server. An **ended** session keeps its entry without the token: after a restart the app still knows that
 * this user's session ended, so it can go on showing cached content instead of starting like a fresh install.
 */
@Serializable
internal data class StoredSession(
    val token: String? = null,
    val userId: String? = null,
    val userName: String? = null,
    val endedAs: AuthState.Reason? = null,
    val endReason: SessionEndReason? = null,
) {
    /** Never the token: a data class would print it into any log line that mentions this object. */
    override fun toString(): String = "StoredSession(hasToken=${token != null}, endedAs=$endedAs, endReason=$endReason)"
}

/** One [StoredSession] per server id, in the [SecureStore]. */
@Inject
class SessionStore internal constructor(private val store: SecureStore, private val json: Json) {

    private val logTag = logTag()

    internal suspend fun read(serverId: String): StoredSession? = store.read(key(serverId))?.let { text ->
        try {
            json.decodeFromString<StoredSession>(text)
        } catch (_: SerializationException) {
            // The exception's message quotes the input, which holds the token: report the fact only.
            Reporter.warn("stored session is unreadable; treating it as no session", where = logTag)
            null
        }
    }

    internal suspend fun write(serverId: String, session: StoredSession) = store.write(key(serverId), json.encodeToString(session))

    internal suspend fun delete(serverId: String) = store.delete(key(serverId))

    private fun key(serverId: String) = "session:$serverId"
}
