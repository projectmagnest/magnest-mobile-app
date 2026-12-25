package io.projectmagnest.library.domain.kept

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.text.UrlEncoder
import io.projectmagnest.library.domain.LibraryImage
import io.projectmagnest.library.domain.LibraryOwner
import kotlin.time.Instant

/** The newest images of a library as a file on the phone, one file per owner. The previews are kept by `KeptImages`. */
@Inject
@SingleIn(AppScope::class)
class KeptLibrary internal constructor(private val files: LocalFiles, private val json: Json) {

    private class Snapshot(val owner: LibraryOwner, val images: List<LibraryImage>)

    private val logTag = logTag()

    /** What was written last, so a screen sees it without reading the file again. */
    private val written = MutableStateFlow<Snapshot?>(null)

    internal fun images(owner: LibraryOwner): Flow<List<LibraryImage>> = written
        .onStart { if (written.value?.owner != owner) load(owner) }
        .map { snapshot -> snapshot?.takeIf { it.owner == owner }?.images.orEmpty() }
        .distinctUntilChanged()

    internal suspend fun write(owner: LibraryOwner, images: List<LibraryImage>) {
        files.write(FOLDER, fileName(owner), json.encodeToString(images.map { it.toDto() }))
        written.value = Snapshot(owner, images)
    }

    internal suspend fun isEmpty(owner: LibraryOwner): Boolean = fileName(owner) !in files.names(FOLDER)

    /** Returns whether anything of another owner was there. */
    internal suspend fun deleteAllBut(owner: LibraryOwner?): Boolean {
        val others = files.names(FOLDER) - listOfNotNull(owner?.let(::fileName)).toSet()
        others.forEach { files.delete(FOLDER, it) }
        written.update { snapshot -> snapshot?.takeIf { it.owner == owner } }
        return others.isNotEmpty()
    }

    private suspend fun load(owner: LibraryOwner) {
        val text = files.read(FOLDER, fileName(owner)) ?: return
        val before = written.value
        try {
            // Something newer may have been written meanwhile: it stays.
            written.compareAndSet(before, Snapshot(owner, json.decodeFromString<List<KeptImageDto>>(text).map { it.toDomain() }))
        } catch (_: IllegalArgumentException) {
            // Bad JSON or a bad date. Without the exception: its message quotes the file.
            Reporter.warn("the kept library is unreadable", where = logTag)
        }
    }

    /** Both ids come from the server, so they are encoded; the comma is not part of an encoded text. */
    private fun fileName(owner: LibraryOwner) = "${UrlEncoder.encode(owner.serverId)},${UrlEncoder.encode(owner.userId)}.json"

    private companion object {
        const val FOLDER = "library"
    }
}

@Serializable
internal data class KeptImageDto(
    val id: String,
    val width: Int,
    val height: Int,
    val savedAt: Instant,
    val title: String? = null,
    val animatedFormat: String? = null,
)

private fun LibraryImage.toDto() = KeptImageDto(id, width, height, savedAt, title, animatedFormat)

private fun KeptImageDto.toDomain() = LibraryImage(id, width, height, savedAt, title, animatedFormat)
