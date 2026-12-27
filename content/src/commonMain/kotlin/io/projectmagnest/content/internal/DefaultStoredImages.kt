package io.projectmagnest.content.internal

import io.projectmagnest.content.ContentChanges
import io.projectmagnest.libcommon.security.secureRandomBytes
import io.projectmagnest.content.ImageConversion
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.auth.owner
import io.projectmagnest.content.KeptContent
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.StoredFile
import io.projectmagnest.content.StoredImageResult
import io.projectmagnest.content.StoredImages
import io.projectmagnest.content.di.ContentScope
import io.projectmagnest.content.fileKey
import io.projectmagnest.files.local.LocalFiles
import io.projectmagnest.files.local.NoBackupFolder
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.libcommon.text.UrlEncoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * One folder per owner; a file is called `<image id>.<bytes>.<format>`. The order in which they were used is kept next to them, because the
 * file system does not tell it. Everything happens one after another, so a file is never loaded twice nor deleted while it is written.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<StoredImages>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class DefaultStoredImages internal constructor(
    private val loader: StoredImageLoader,
    private val auth: AuthManager,
    private val changes: ContentChanges,
    private val root: NoBackupFolder,
    files: LocalFiles,
    json: Json,
    private val dispatchers: DispatcherProvider,
    @param:ContentScope private val scope: CoroutineScope,
) : StoredImages, StartupTask {

    private val logTag = logTag()
    private val disk = SystemFileSystem
    private val guard = Mutex()
    private val used = KeptContent("stored-images-used", ListSerializer(String.serializer()), files, json)
    private val folder get() = Path(root.path, "stored-images")
    private val converted get() = Path(root.path, "converted-images")

    /** Settable for tests. */
    internal var maxBytes = MAX_BYTES

    override fun start() {
        scope.launch { changes.leaving.collect(::forget) }
        scope.launch { changes.outdatedFiles.collect(::forget) }
        scope.launch {
            // Nothing is being converted yet: these are from an app that was closed in the middle.
            guard.withLock { withContext(dispatchers.io) { deleteConverted() } }
            auth.authState.filter { it != AuthState.Initializing }.map { it.owner }.distinctUntilChanged().collect { owner ->
                guard.withLock { withContext(dispatchers.io) { deleteAllBut(owner) } }
                used.deleteAllBut(owner)
            }
        }
    }

    /** What is in the trash must not be on the phone any more (MOB-LIB-12), nor an original that was compressed. It is loaded again when needed.
     * @param imageIds `null`: of every image. */
    private suspend fun forget(imageIds: Set<String>?) = guard.withLock {
        withContext(dispatchers.io) {
            val owner = auth.authState.value.owner ?: return@withContext
            val place = Path(folder, owner.fileKey())
            val prefixes = imageIds?.map { "${UrlEncoder.encode(it)}." }
            try {
                names(place).filter { name ->
                    prefixes == null || prefixes.any(name::startsWith)
                }.forEach { disk.delete(Path(place, it), mustExist = false) }
            } catch (e: IOException) {
                Reporter.warn("a file that is not wanted any more could not be deleted", where = logTag, exception = e)
            }
        }
    }

    override suspend fun get(owner: SessionOwner, imageId: String, file: StoredFile?): StoredImageResult = guard.withLock {
        withContext(dispatchers.io) {
            try {
                val place = Path(folder, owner.fileKey())
                val prefix = "${UrlEncoder.encode(imageId)}."
                val kept = names(place).filter { it.startsWith(prefix) && !it.endsWith(UNFINISHED) }
                val name = if (file == null) kept.firstOrNull() else "$prefix${file.size}.${UrlEncoder.encode(file.format)}"
                if (name == null) return@withContext StoredImageResult.Failed(ListFailure.Unavailable)
                if (name !in kept) {
                    load(owner, imageId, place, name)?.let { return@withContext StoredImageResult.Failed(it) }
                    // The file it had before it was compressed.
                    kept.forEach { disk.delete(Path(place, it), mustExist = false) }
                }
                remember(owner, place, name)
                StoredImageResult.Ready(Path(place, name))
            } catch (e: IOException) {
                Reporter.warn("a stored image could not be used", where = logTag, exception = e)
                StoredImageResult.Failed(ListFailure.Unavailable)
            }
        }
    }

    override suspend fun convert(owner: SessionOwner, imageId: String, to: ImageConversion): StoredImageResult = withContext(
        dispatchers.io,
    ) {
        val target = Path(converted, "${secureRandomBytes(NAME_BYTES).toHexString()}.${to.format}")
        var isReady = false
        try {
            disk.createDirectories(converted)
            val failure = loader.load(owner.serverId, imageId, target, to)
            isReady = failure == null
            if (failure == null) StoredImageResult.Ready(target) else StoredImageResult.Failed(failure)
        } catch (e: IOException) {
            Reporter.warn("a converted image could not be kept", where = logTag, exception = e)
            StoredImageResult.Failed(ListFailure.Unavailable)
        } finally {
            if (!isReady) disk.delete(target, mustExist = false)
        }
    }

    /** Whoever looks sees no file or the complete one. */
    private suspend fun load(owner: SessionOwner, imageId: String, place: Path, name: String): ListFailure? {
        disk.createDirectories(place)
        val unfinished = Path(place, name + UNFINISHED)
        try {
            loader.load(owner.serverId, imageId, unfinished)?.let { return it }
            disk.atomicMove(unfinished, Path(place, name))
            return null
        } finally {
            disk.delete(unfinished, mustExist = false)
        }
    }

    private suspend fun remember(owner: SessionOwner, place: Path, name: String) {
        val names = names(place)
        val order = used.of(owner).first().orEmpty().filter { it in names && it != name } + name
        // One that is missing in the order was used before anything was remembered.
        val oldestFirst = (names - order.toSet()) + order
        var total = 0L
        val staying = oldestFirst.asReversed().takeWhile { each ->
            total += disk.metadataOrNull(Path(place, each))?.size ?: 0
            total <= maxBytes || each == name
        }
        (names - staying.toSet()).forEach { disk.delete(Path(place, it), mustExist = false) }
        used.write(owner, staying.asReversed())
    }

    private fun deleteAllBut(owner: SessionOwner?) = try {
        names(folder).filter { it != owner?.fileKey() }.forEach { other ->
            val place = Path(folder, other)
            names(place).forEach { disk.delete(Path(place, it), mustExist = false) }
            disk.delete(place, mustExist = false)
            Reporter.debug("the stored images of another owner were deleted", where = logTag)
        }
        // What an app that was closed in the middle left behind.
        if (owner != null) {
            val place = Path(folder, owner.fileKey())
            names(place).filter { it.endsWith(UNFINISHED) }.forEach { disk.delete(Path(place, it), mustExist = false) }
        }
        Unit
    } catch (e: IOException) {
        Reporter.warn("stored images could not be deleted", where = logTag, exception = e)
    }

    private fun deleteConverted() = try {
        names(converted).forEach { disk.delete(Path(converted, it), mustExist = false) }
    } catch (e: IOException) {
        Reporter.warn("converted images could not be deleted", where = logTag, exception = e)
    }

    private fun names(path: Path) = if (disk.exists(path)) disk.list(path).map { it.name } else emptyList()

    internal companion object {
        const val MAX_BYTES = 200L * 1024 * 1024
        const val UNFINISHED = ".tmp"
        const val NAME_BYTES = 8
    }
}
