package io.projectmagnest.library.domain

import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

/**
 * One image of the user's library.
 *
 * @param width in pixels, as the image is shown.
 * @param title the user's own, if there is one.
 * @param animatedFormat the name of the format of a moving image, such as `GIF`; `null` for every other image.
 */
data class LibraryImage(
    val id: String,
    val width: Int,
    val height: Int,
    val savedAt: Instant,
    val title: String? = null,
    val animatedFormat: String? = null,
)

/** Whose library it is. Everything that is loaded or kept belongs to exactly one owner. */
data class LibraryOwner(val serverId: String, val userId: String)

/** @param address where the owner's server is reached right now. It changes between home and away; the library does not. */
data class LibrarySource(val owner: LibraryOwner, val address: String)

/**
 * @param times how often the server was reached since the app started. Every new time, what is on screen may be out of date.
 * @param isLost no address works. The host tells the user, the screen does not.
 */
data class ServerContact(val times: Int = 0, val isLost: Boolean = false)

sealed interface LibraryPageResult {
    /** @param next where the following page starts; `null` after the last one. */
    data class Loaded(val images: List<LibraryImage>, val next: String?) : LibraryPageResult

    /** The server no longer knows the position: load the list from its start. */
    data object CursorExpired : LibraryPageResult

    /** The host reacts to the end of a session, the screen does not (DATA-18). */
    data object SessionExpired : LibraryPageResult

    /** Nothing is known: no connection, or trouble on the server. Trying again may help. */
    data object Unavailable : LibraryPageResult
}

/** The only thing the library ViewModel talks to. */
interface LibraryInteractor {

    /** `null` while nobody is signed in. A session that ended on its own keeps its library. */
    val source: Flow<LibrarySource?>

    /** Emits the current state first. */
    val contact: Flow<ServerContact>

    /** Images of this phone that are not in the library yet, also those that need the user (MOB-IMG-12). */
    val openUploads: Flow<Int>

    /** The user asks for the server: does not wait for the next quiet try. Does nothing while it is reached. */
    fun findServer()

    /** The newest images as they were kept on the phone, again after every change. Empty when nothing is kept. */
    fun kept(owner: LibraryOwner): Flow<List<LibraryImage>>

    /** Newest first. The first page also renews what is kept on the phone, in the background. */
    suspend fun loadPage(cursor: String?, size: Int): LibraryPageResult

    /** The small preview of an image at the server's current address. Not to be stored (IMG-03). */
    fun previewUrl(imageId: String): String?
}
