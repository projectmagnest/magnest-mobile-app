package io.projectmagnest.saving.domain.draft

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.Source
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import io.projectmagnest.files.local.NoBackupFolder
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.security.secureRandomBytes
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.localimages.CropRect
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.ImageInspector
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.localimages.ScreenshotDetector
import io.projectmagnest.saving.domain.di.SavingScope
import io.projectmagnest.saving.domain.frame.FoundFrame
import io.projectmagnest.saving.domain.frame.FrameFinder
import kotlin.time.Duration.Companion.seconds

/**
 * An image that lies in the app and is not saved yet.
 *
 * @param screenshot `null` for an ordinary image.
 * @param frame where the picture of a screenshot seems to be.
 * @param crop the part the user wants to save; `null`: all of it.
 */
data class DraftImage(
    val file: Path,
    val name: String?,
    val image: LocalImage,
    val screenshot: Screenshot? = null,
    val frame: FoundFrame? = null,
    val crop: CropRect? = null,
)

sealed interface DraftResult {
    data class Ready(val draft: DraftImage) : DraftResult
    data class Refused(val reason: Refusal) : DraftResult
}

/** Why an image cannot be saved, as far as the phone can tell. */
enum class Refusal {
    /** No image, or a format the server does not take. */
    NOT_SUPPORTED,

    /** The other app does not hand it out, or no longer. */
    UNREADABLE,

    /** Larger than any server would take. */
    TOO_LARGE,

    /** No room for the copy. */
    PHONE_FULL,
}

/**
 * The images of the shares that are open right now, one folder per share, outside of backups. Access to a shared image can end with the
 * window that received it, so each one is copied before the user has decided anything.
 */
interface Drafts {

    /** The name of a new, empty draft. */
    fun new(): String

    /** Copies one image and says what it is. A copy that is there already, after the app was restarted, is used again. */
    suspend fun copy(draft: String, index: Int, address: String): DraftResult

    /**
     * Gives the folder of the draft to [take], which moves it away and returns `true`, or leaves it as it is. After `true` the draft is
     * over: discarding it does nothing.
     */
    suspend fun handOver(draft: String, take: suspend (Path) -> Boolean): Boolean

    /** Deletes the draft, at once or as soon as a running copy has stopped. Returns immediately. */
    fun discard(draft: String)
}

/** @param maxBytes far above a server's limit. It only stops an app that never ends its "image" from filling the phone. */
data class DraftLimits(val maxBytes: Long = 250L * 1024 * 1024)

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<Drafts>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class FileDrafts internal constructor(
    private val shared: SharedImages,
    private val inspector: ImageInspector,
    private val screenshots: ScreenshotDetector,
    private val frames: FrameFinder,
    private val root: NoBackupFolder,
    private val dispatchers: DispatcherProvider,
    private val limits: DraftLimits,
    @SavingScope private val scope: CoroutineScope,
) : Drafts,
    StartupTask {

    private class Open {
        /** Held while a file is written, so that a draft is deleted after its last write and not before. */
        val files = Mutex()
        var isDiscarded = false
    }

    private val logTag = logTag()
    private val disk = SystemFileSystem
    private val folder get() = Path(root.path, "drafts")

    private val guard = Mutex()
    private val open = mutableMapOf<String, Open>()

    /** A sheet that was killed leaves its images behind. One that Android brings back has claimed them again by then. */
    override fun start() {
        scope.launch {
            delay(CLEAN_UP_AFTER)
            deleteLeftovers()
        }
    }

    override fun new(): String = secureRandomBytes(8).toHexString()

    override suspend fun copy(draft: String, index: Int, address: String): DraftResult = withContext(dispatchers.io) {
        val state = guard.withLock { open.getOrPut(draft, ::Open) }
        state.files.withLock {
            if (state.isDiscarded) DraftResult.Refused(Refusal.UNREADABLE) else copyInto(Path(folder, draft), index, address)
        }
    }

    override suspend fun handOver(draft: String, take: suspend (Path) -> Boolean): Boolean {
        val state = guard.withLock { open.getOrPut(draft, ::Open) }
        return state.files.withLock { (!state.isDiscarded && take(Path(folder, draft))).also { if (it) state.isDiscarded = true } }
    }

    override fun discard(draft: String) {
        scope.launch {
            val state = guard.withLock { open.getOrPut(draft, ::Open) }
            state.isDiscarded = true
            state.files.withLock { withContext(dispatchers.io) { delete(Path(folder, draft)) } }
        }
    }

    private suspend fun deleteLeftovers() = withContext(dispatchers.io) {
        guard.withLock {
            val all = if (disk.exists(folder)) disk.list(folder) else emptyList()
            all.filterNot { it.name in open }.forEach(::delete)
        }
    }

    private suspend fun copyInto(target: Path, index: Int, address: String): DraftResult {
        val file = Path(target, "$index")
        val image = shared.open(address)
        val name = image?.name
        try {
            if (disk.exists(file)) return describe(file, name)
            if (image == null) return DraftResult.Refused(Refusal.UNREADABLE)
            val unfinished = Path(target, "$index$UNFINISHED")
            val refusal = try {
                disk.createDirectories(target)
                write(image.content.buffered(), unfinished)
            } catch (e: IOException) {
                Reporter.warn("a shared image could not be copied", where = logTag, exception = e)
                Refusal.PHONE_FULL
            }
            if (refusal != null) {
                disk.delete(unfinished, mustExist = false)
                return DraftResult.Refused(refusal)
            }
            disk.atomicMove(unfinished, file)
            return describe(file, name)
        } finally {
            image?.content?.closeQuietly()
        }
    }

    /** Throws only for a failure of our own disk. What goes wrong on the other app's side is a [Refusal]. */
    private suspend fun write(content: Source, target: Path): Refusal? {
        val format = try {
            ImageFormat.peek(content)
        } catch (_: IOException) {
            return Refusal.UNREADABLE
        }
        // Before anything is written: a film or an archive is not copied only to be refused.
        if (format == null) return Refusal.NOT_SUPPORTED
        var total = 0L
        val chunk = Buffer()
        disk.sink(target).use { sink ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = try {
                    content.readAtMostTo(chunk, CHUNK)
                } catch (_: IOException) {
                    return Refusal.UNREADABLE
                }
                if (read < 0) return null
                total += read
                if (total > limits.maxBytes) return Refusal.TOO_LARGE
                sink.write(chunk, chunk.size)
            }
        }
    }

    private suspend fun describe(file: Path, name: String?): DraftResult {
        val image = inspector.inspect(file)
        if (image != null) {
            val screenshot = screenshots.detect(file, image, name)
            val frame = if (screenshot == null) null else frames.find(file, image)
            return DraftResult.Ready(DraftImage(file, name, image, screenshot, frame))
        }
        disk.delete(file, mustExist = false)
        return DraftResult.Refused(Refusal.NOT_SUPPORTED)
    }

    private fun delete(draft: Path) = try {
        if (disk.exists(draft)) {
            disk.list(draft).forEach { disk.delete(it) }
            disk.delete(draft)
        }
        Unit
    } catch (e: IOException) {
        Reporter.warn("a draft could not be deleted", where = logTag, exception = e)
    }

    private fun AutoCloseable.closeQuietly() = try {
        close()
    } catch (_: IOException) {
        // Everything needed was read, or the failure is known already.
    }

    internal companion object {
        const val CHUNK = 64L * 1024
        const val UNFINISHED = ".tmp"
        val CLEAN_UP_AFTER = 30.seconds
    }
}
