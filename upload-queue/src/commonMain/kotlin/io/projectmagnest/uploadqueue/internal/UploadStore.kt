package io.projectmagnest.uploadqueue.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.files.Path
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.uploadqueue.NewBatch
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** The one list of all uploads, of every owner, in step with the files. Nothing here decides what is sent. */
@Inject
@SingleIn(AppScope::class)
class UploadStore internal constructor(
    private val files: QueueFiles,
    private val dispatchers: DispatcherProvider,
    private val clock: Clock,
) {
    private val logTag = logTag()

    /** One change of the files at a time. */
    private val guard = Mutex()
    private var isRead = false
    private val mUploads = MutableStateFlow<List<Upload>?>(null)

    /** The oldest first; `null` until the files have been read. */
    internal val uploads: StateFlow<List<Upload>?> = mUploads.asStateFlow()

    internal suspend fun load() = change { it }

    @OptIn(ExperimentalUuidApi::class)
    internal suspend fun add(folder: Path, batch: NewBatch): Boolean {
        val now = clock.now()
        return change { queued ->
            queued + files.add(folder, name = Uuid.random().toHexString(), batch.uploads) { new, id, file ->
                Upload(
                    id = id,
                    key = Uuid.random().toString(),
                    owner = batch.owner,
                    target = batch.target,
                    quality = batch.quality,
                    image = new.image,
                    name = new.name,
                    file = file,
                    addedAt = now,
                    screenshot = new.screenshot,
                    crop = new.crop,
                )
            }
        }
    }

    /** Changes what [id] stands for right now. `false`: it is gone, or the phone did not store the change. */
    internal suspend fun update(id: String, block: (Upload) -> Upload): Boolean = update(setOf(id), block)

    /** One change for all of them. `true`: at least one was still there. */
    internal suspend fun update(ids: Set<String>, block: (Upload) -> Upload): Boolean {
        var isChanged = false
        change { queued ->
            queued.map { upload -> if (upload.id in ids) files.update(block(upload)).also { isChanged = true } else upload }
        }
        return isChanged
    }

    internal suspend fun delete(which: (Upload) -> Boolean) = change { queued ->
        val (gone, kept) = queued.partition(which)
        // Off the list first: nobody may start to send what is being deleted.
        mUploads.value = kept
        gone.forEach(files::delete)
        kept
    }

    /** Once begun, a change ends: a sheet that closes must not leave the files and the list apart. */
    private suspend fun change(block: (List<Upload>) -> List<Upload>): Boolean = withContext(NonCancellable + dispatchers.io) {
        guard.withLock {
            try {
                if (!isRead) {
                    mUploads.value = files.readAll()
                    isRead = true
                }
                mUploads.value = block(mUploads.value.orEmpty())
                true
            } catch (e: IOException) {
                Reporter.error("the upload queue could not be changed", where = logTag, exception = e)
                false
            }
        }
    }
}
