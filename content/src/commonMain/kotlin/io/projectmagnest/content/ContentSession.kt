package io.projectmagnest.content

import io.projectmagnest.auth.SessionOwner
import kotlinx.coroutines.flow.Flow

/** @param address where the owner's server is reached right now. It changes between home and away; what belongs to the owner does not. */
data class ContentSource(val owner: SessionOwner, val address: String)

/**
 * @param times how often the server was reached since the app started. Every new time, and after every change made on this phone, what is on screen may be out of date.
 * @param isLost no address works. The host tells the user, the screen does not.
 */
data class ServerContact(val times: Int = 0, val isLost: Boolean = false)

/** Whose images are shown, and when they are worth loading again. The same for every screen with content of the server (PRJ-SRV-11). */
interface ContentSession {

    /** `null` while nobody is signed in. A session that ended on its own keeps its content. */
    val source: Flow<ContentSource?>

    /** Emits the current state first. */
    val contact: Flow<ServerContact>

    /**
     * Whether something can be changed right now: the server is reached and the session is alive. Otherwise such actions are greyed out; they
     * are never kept for later (MOB-CONN-8).
     */
    val canEdit: Flow<Boolean>

    /**
     * Whether the server knows sections and hidden collections (API 1.5.0), as far as it was heard last. Otherwise neither is offered
     * and a collection shows all its images (MOB-LIB-14, 15).
     */
    val knowsSections: Flow<Boolean>

    /** The user asks for the server: does not wait for the next quiet try. Does nothing while it is reached. */
    fun findServer()
}
