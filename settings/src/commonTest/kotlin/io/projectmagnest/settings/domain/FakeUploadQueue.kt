package io.projectmagnest.settings.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.io.files.Path
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.uploadqueue.NewBatch
import io.projectmagnest.uploadqueue.QueuedUpload
import io.projectmagnest.uploadqueue.UploadQueue
import io.projectmagnest.uploadqueue.UploadState
import io.projectmagnest.uploadqueue.UploadTarget
import kotlin.time.Instant

internal class FakeUploadQueue(private val calls: MutableList<String>) : UploadQueue {
    override val uploads = MutableStateFlow(emptyList<QueuedUpload>())
    override suspend fun add(folder: Path, batch: NewBatch) = true
    override fun retryNow() = Unit
    override fun onNotificationsAnswered() = Unit
    override fun onShown(isShown: Boolean) = Unit
    override suspend fun retry(id: String) = Unit
    override suspend fun saveAnyway(id: String) = Unit
    override suspend fun delete(id: String) = Unit
    override suspend fun deleteAll() {
        calls += "delete uploads"
    }

    /** One upload per state. */
    fun hold(vararg states: UploadState) {
        uploads.value = states.mapIndexed { index, state ->
            val image = LocalImage(ImageFormat.PNG, 5, 4, 3, isAnimated = false)
            QueuedUpload("$index", UploadTarget(), image, null, null, Instant.fromEpochSeconds(0), state)
        }
    }
}
