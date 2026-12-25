package io.projectmagnest.files.local

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag

/** The app's own folder for what must never be part of a backup or move to a new phone. The system does not empty it. */
interface NoBackupFolder {
    val path: Path
}

/**
 * Small text files in the [NoBackupFolder]. They are copies of what the server has: a failure is reported and otherwise means
 * "nothing is kept" (DATA-46). A file name must not contain `/`; encode what comes from outside.
 */
interface LocalFiles {
    /** `null` when there is no such file. */
    suspend fun read(folder: String, name: String): String?

    /** Replaces the file as a whole: whoever reads it sees the old text or the new one. */
    suspend fun write(folder: String, name: String, text: String)
    suspend fun delete(folder: String, name: String)
    suspend fun names(folder: String): List<String>
}

@Inject
@ContributesBinding(AppScope::class)
class NoBackupFiles internal constructor(
    private val root: NoBackupFolder,
    private val dispatchers: DispatcherProvider,
) : LocalFiles {

    private val logTag = logTag()
    private val disk = SystemFileSystem

    override suspend fun read(folder: String, name: String): String? = onDisk(null) {
        val file = Path(root.path, folder, name)
        if (disk.exists(file)) disk.source(file).buffered().use { it.readString() } else null
    }

    override suspend fun write(folder: String, name: String, text: String) = onDisk(Unit) {
        disk.createDirectories(Path(root.path, folder))
        val unfinished = Path(root.path, folder, name + UNFINISHED)
        disk.sink(unfinished).buffered().use { it.writeString(text) }
        disk.atomicMove(unfinished, Path(root.path, folder, name))
    }

    override suspend fun delete(folder: String, name: String) = onDisk(Unit) {
        disk.delete(Path(root.path, folder, name), mustExist = false)
    }

    override suspend fun names(folder: String): List<String> = onDisk(emptyList()) {
        val path = Path(root.path, folder)
        if (disk.exists(path)) disk.list(path).map { it.name } else emptyList()
    }

    private suspend fun <T> onDisk(otherwise: T, block: () -> T): T = withContext(dispatchers.io) {
        try {
            block()
        } catch (e: IOException) {
            Reporter.warn("a local file could not be used", where = logTag, exception = e)
            otherwise
        }
    }

    private companion object {
        const val UNFINISHED = ".tmp"
    }
}
