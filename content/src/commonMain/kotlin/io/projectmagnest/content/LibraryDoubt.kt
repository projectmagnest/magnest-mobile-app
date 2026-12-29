package io.projectmagnest.content

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.auth.owner
import io.projectmagnest.files.local.LocalFiles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Whether the library that is kept on the phone may show images that are hidden by now (MOB-LIB-15). Which images are hidden, only the
 * server decides, so the app cannot take out single ones: while there is a doubt, nothing kept is shown, until a newer list has arrived.
 *
 * The doubt is written to the phone **before** the request that may hide something. So it also holds when the answer never comes, the app
 * is closed or the phone loses its connection right after.
 */
@Inject
@SingleIn(AppScope::class)
class LibraryDoubt(
    private val auth: AuthManager,
    private val changes: ContentChanges,
    files: LocalFiles,
    json: Json,
) {
    private val content = KeptContent("library-doubt", KeptDoubt.serializer(), files, json)

    /** Counts the beginning and the end of every such change. */
    private val turns = MutableStateFlow(0L)

    fun isOpen(owner: SessionOwner): Flow<Boolean> = content.of(owner).map { it?.isOpen == true }.distinctUntilChanged()

    /** Take it before the library is asked for. */
    fun mark(): Long = turns.value

    /** A list of the library is kept that was asked for at [since]. It ends the doubt, unless something else began meanwhile. */
    suspend fun settle(owner: SessionOwner, since: Long) =
        content.update(owner) { if (turns.value == since) it.copy(isOpen = false) else it }

    /** The server listed collections. @param isAll there are no others. */
    suspend fun onListed(hasHidden: Boolean, isAll: Boolean = false) {
        val owner = auth.authState.value.owner ?: return
        if (hasHidden || isAll) content.update(owner, KeptDoubt()) { it.copy(hasHidden = hasHidden) }
    }

    /**
     * Runs a [change] that may hide images.
     *
     * @param isCertain `false`: it hides something only if the user has hidden collections. As long as the phone knows of none, there is no
     *   doubt.
     * @param isUndone the server certainly did nothing.
     */
    suspend fun <T> during(isCertain: Boolean, isUndone: (T) -> Boolean, change: suspend () -> T): T {
        val owner = auth.authState.value.owner ?: return change()
        val before = content.of(owner).first() ?: KeptDoubt()
        if (!isCertain && !before.hasHidden) return change()
        val own = turns.updateAndGet { it + 1 }
        content.update(owner, KeptDoubt()) { it.copy(isOpen = true) }
        val result = change()
        if (isUndone(result)) {
            if (!before.isOpen) settle(owner, own)
        } else {
            // What was asked for meanwhile may still be the library from before.
            turns.updateAndGet { it + 1 }
            changes.onLibraryChanged()
        }
        return result
    }

    suspend fun deleteAllBut(owner: SessionOwner?) = content.deleteAllBut(owner)
}

/** @param hasHidden the user has hidden collections, as far as the phone knows. */
@Serializable
internal data class KeptDoubt(val isOpen: Boolean = false, val hasHidden: Boolean = false)
