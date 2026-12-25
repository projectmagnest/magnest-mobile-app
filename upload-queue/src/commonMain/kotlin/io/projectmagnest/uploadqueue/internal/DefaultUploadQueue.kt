package io.projectmagnest.uploadqueue.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.files.Path
import io.projectmagnest.libcommon.coroutines.DispatcherProvider
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.uploadqueue.NewBatch
import io.projectmagnest.uploadqueue.QueuedUpload
import io.projectmagnest.uploadqueue.UploadQueue
import io.projectmagnest.uploadqueue.di.UploadScope
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<UploadQueue>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class DefaultUploadQueue internal constructor(
    private val files: QueueFiles,
    private val dispatchers: DispatcherProvider,
    private val clock: Clock,
    @UploadScope private val scope: CoroutineScope,
) : UploadQueue,
    StartupTask {

    private val logTag = logTag()

    /** One change of the files at a time. */
    private val guard = Mutex()
    private var isRead = false
    private val mUploads = MutableStateFlow(emptyList<QueuedUpload>())

    override val uploads: StateFlow<List<QueuedUpload>> = mUploads.asStateFlow()

    override fun start() {
        scope.launch { change { it } }
    }

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun add(folder: Path, batch: NewBatch): Boolean {
        val now = clock.now()
        return change { queued ->
            queued + files.add(folder, name = Uuid.random().toHexString(), batch.uploads) { new, id, file ->
                QueuedUpload(
                    id = id,
                    key = Uuid.random().toString(),
                    owner = batch.owner,
                    target = batch.target,
                    quality = batch.quality,
                    image = new.image,
                    name = new.name,
                    file = file,
                    addedAt = now,
                )
            }
        }
    }

    /** Once begun, a change ends: a sheet that closes must not leave the files and the list apart. */
    private suspend fun change(block: (List<QueuedUpload>) -> List<QueuedUpload>): Boolean = withContext(NonCancellable + dispatchers.io) {
        guard.withLock {
            try {
                if (!isRead) {
                    mUploads.value = files.readAll()
                    isRead = true
                }
                mUploads.value = block(mUploads.value)
                true
            } catch (e: IOException) {
                Reporter.error("the upload queue could not be changed", where = logTag, exception = e)
                false
            }
        }
    }
}
