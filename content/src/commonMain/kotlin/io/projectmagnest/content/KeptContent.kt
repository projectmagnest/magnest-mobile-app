package io.projectmagnest.content

import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.text.UrlEncoder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Content of the server that stays on the phone, one JSON file per owner in [folder] (PRJ-DATA-01). One instance per folder: it
 * remembers what was written last, so a screen sees that without reading the file again.
 */
class KeptContent<T : Any>(
    private val folder: String,
    private val serializer: KSerializer<T>,
    private val files: LocalFiles,
    private val json: Json,
) {
    private class Snapshot<T>(val owner: SessionOwner, val content: T)

    private val logTag = logTag()
    private val guard = Mutex()
    private val written = MutableStateFlow<Snapshot<T>?>(null)

    /** `null` while nothing is kept, or nothing readable; again after every change. */
    fun of(owner: SessionOwner): Flow<T?> = written
        .onStart { if (written.value?.owner != owner) load(owner) }
        .map { snapshot -> snapshot?.takeIf { it.owner == owner }?.content }
        .distinctUntilChanged()

    suspend fun write(owner: SessionOwner, content: T) = guard.withLock { store(owner, content) }

    /** Changes what is kept. @param orElse what to start from while there is nothing; `null`: then nothing happens. */
    suspend fun update(owner: SessionOwner, orElse: T? = null, change: (T) -> T) = guard.withLock {
        val known = of(owner).first()
        val after = change(known ?: orElse ?: return@withLock)
        if (after != known) store(owner, after)
    }

    private suspend fun store(owner: SessionOwner, content: T) {
        files.write(folder, fileName(owner), json.encodeToString(serializer, content))
        written.value = Snapshot(owner, content)
    }

    suspend fun isEmpty(owner: SessionOwner): Boolean = fileName(owner) !in files.names(folder)

    /** Returns whether anything of another owner was there. */
    suspend fun deleteAllBut(owner: SessionOwner?): Boolean {
        val others = files.names(folder) - listOfNotNull(owner?.let(::fileName)).toSet()
        others.forEach { files.delete(folder, it) }
        written.update { snapshot -> snapshot?.takeIf { it.owner == owner } }
        return others.isNotEmpty()
    }

    private suspend fun load(owner: SessionOwner) {
        val text = files.read(folder, fileName(owner)) ?: return
        val before = written.value
        try {
            // Something newer may have been written meanwhile: it stays.
            written.compareAndSet(before, Snapshot(owner, json.decodeFromString(serializer, text)))
        } catch (_: IllegalArgumentException) {
            // Bad JSON or a bad date. Without the exception: its message quotes the file.
            Reporter.warn("what was kept in $folder is unreadable", where = logTag)
        }
    }

    private fun fileName(owner: SessionOwner) = "${owner.fileKey()}.json"
}

/** A name for what belongs to this owner. Both ids come from the server, so they are encoded; the comma is not part of an encoded text. */
internal fun SessionOwner.fileKey() = "${UrlEncoder.encode(serverId)},${UrlEncoder.encode(userId)}"
