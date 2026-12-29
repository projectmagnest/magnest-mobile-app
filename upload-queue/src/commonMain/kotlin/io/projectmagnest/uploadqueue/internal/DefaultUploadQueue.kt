package io.projectmagnest.uploadqueue.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.io.files.Path
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.owner
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.uploadqueue.NewBatch
import io.projectmagnest.uploadqueue.QueuedUpload
import io.projectmagnest.uploadqueue.UploadQueue
import io.projectmagnest.uploadqueue.UploadState

@Inject
@ContributesBinding(AppScope::class)
class DefaultUploadQueue internal constructor(
    private val store: UploadStore,
    private val engine: UploadEngine,
    private val auth: AuthManager,
    private val manager: ServerManager,
    private val notices: UploadNotices,
) : UploadQueue {

    /** What applies to every image that waits; `null` when only its own pause counts. */
    private val common: Flow<UploadState?> =
        combine(auth.authState, manager.connection, engine.isHeldBack) { session, connection, isHeldBack ->
            when {
                session !is AuthState.Authenticated -> UploadState.WaitingForSignIn
                isHeldBack -> UploadState.WaitingForWifi
                connection is ServerConnection.Unreachable -> UploadState.WaitingForServer
                else -> null
            }
        }

    override val uploads: Flow<List<QueuedUpload>> = combine(
        store.uploads.filterNotNull(),
        auth.authState,
        common,
        engine.running,
        engine.paused,
    ) { uploads, session, common, running, paused ->
        uploads.filter { it.owner == session.owner }.map { upload ->
            val state = when (val outcome = upload.outcome) {
                is Outcome.Duplicate -> UploadState.AlreadySaved(outcome.itemId, outcome.collectionId)
                is Outcome.Failed -> UploadState.Failed(outcome.problem)
                is Outcome.Finished -> UploadState.Finished(outcome.at, outcome.itemId)
                null -> when {
                    running?.id == upload.id && common != UploadState.WaitingForSignIn -> UploadState.Uploading(running.percent)
                    common != null -> common
                    upload.id in paused -> UploadState.WaitingForServer
                    else -> UploadState.Waiting
                }
            }
            upload.toQueued(state)
        }
    }.distinctUntilChanged()

    override suspend fun add(folder: Path, batch: NewBatch): Boolean = store.add(folder, batch)

    override fun retryNow() = engine.retryNow()

    override suspend fun retry(id: String) {
        store.update(id) { if ((it.outcome as? Outcome.Failed)?.problem?.canPass == true) it.copy(outcome = null, isTold = false) else it }
    }

    override suspend fun saveAnyway(id: String) {
        store.update(id) { if (it.outcome is Outcome.Duplicate) it.copy(outcome = null, isTold = false, savesDuplicate = true) else it }
    }

    override suspend fun delete(id: String) {
        store.delete { it.id == id && engine.running.value?.id != id }
    }

    override fun onShown(isShown: Boolean) = notices.onQueueShown(isShown)

    override fun onNotificationsAnswered() = notices.onNotificationsAnswered()

    override suspend fun deleteAll() {
        store.delete { true }
    }

    private fun Upload.toQueued(state: UploadState) =
        QueuedUpload(id, target, image, name, file, addedAt, state, missingCollection, missingSection, screenshot, crop)
}
