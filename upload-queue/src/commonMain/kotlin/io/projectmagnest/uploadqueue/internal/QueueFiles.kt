package io.projectmagnest.uploadqueue.internal

import dev.zacsweers.metro.Inject
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.json.Json
import io.projectmagnest.files.local.NoBackupFolder
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.uploadqueue.NewUpload
import io.projectmagnest.uploadqueue.QueuedUpload

/**
 * The queue on the phone's storage: one folder per share with an image `N` and its description `N.json` for each of its images. The
 * folder is moved here as a whole, so a share is in the queue completely or not at all, whatever happens in between. Blocking; failures of
 * the storage are thrown.
 */
@Inject
class QueueFiles internal constructor(private val root: NoBackupFolder, private val sync: FileSync, private val json: Json) {

    private val logTag = logTag()
    private val disk = SystemFileSystem
    private val folder get() = Path(root.path, "uploads")

    /** @param describe the upload for an image and the place its file will have. */
    internal fun add(
        from: Path,
        name: String,
        uploads: List<NewUpload>,
        describe: (NewUpload, id: String, Path) -> QueuedUpload,
    ): List<QueuedUpload> {
        val target = Path(folder, name)
        val added = uploads.map { describe(it, "$name/${it.fileName}", Path(target, it.fileName)) }
        added.forEach { upload ->
            sync.sync(Path(from, upload.file.name))
            write(Path(from, upload.file.name + DESCRIPTION), upload)
        }
        // What the user did not save must not come along.
        val expected = uploads.flatMap { listOf(it.fileName, it.fileName + DESCRIPTION) }.toSet()
        disk.list(from).filterNot { it.name in expected }.forEach { disk.delete(it) }
        sync.sync(from)
        disk.createDirectories(folder)
        disk.atomicMove(from, target)
        try {
            sync.sync(folder)
        } catch (e: IOException) {
            // The share is in the queue already: only a phone that turns off right now could still undo it.
            Reporter.warn("the upload queue could not be secured", where = logTag, exception = e)
        }
        return added
    }

    /** The oldest first. An image whose description cannot be read is left where it is: a later version may understand it. */
    internal fun readAll(): List<QueuedUpload> {
        if (!disk.exists(folder)) return emptyList()
        return disk.list(folder).flatMap { share ->
            disk.list(share).filter { it.name.endsWith(DESCRIPTION) }.mapNotNull { read(share, it) }
        }.sortedWith(compareBy({ it.addedAt }, { it.id.substringBefore('/') }, { it.file.name.toIntOrNull() }))
    }

    /** Whoever reads it sees the old description or the new one. */
    private fun write(file: Path, upload: QueuedUpload) {
        val unfinished = Path(file.parent!!, file.name + UNFINISHED)
        disk.sink(unfinished).buffered().use { it.writeString(json.encodeToString(upload.toStored())) }
        sync.sync(unfinished)
        disk.atomicMove(unfinished, file)
    }

    private fun read(share: Path, description: Path): QueuedUpload? {
        val image = Path(share, description.name.removeSuffix(DESCRIPTION))
        if (!disk.exists(image)) return null
        return try {
            val text = disk.source(description).buffered().use { it.readString() }
            json.decodeFromString<StoredUpload>(text).toUpload("${share.name}/${image.name}", image)
        } catch (e: IOException) {
            Reporter.warn("an image of the queue could not be read", where = logTag, exception = e)
            null
        } catch (_: IllegalArgumentException) {
            // Without the exception: its message quotes the file.
            Reporter.warn("an image of the queue has an unreadable description", where = logTag)
            null
        }
    }

    private companion object {
        const val DESCRIPTION = ".json"
        const val UNFINISHED = ".tmp"
    }
}
