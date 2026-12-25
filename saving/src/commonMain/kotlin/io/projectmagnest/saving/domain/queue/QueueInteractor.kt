package io.projectmagnest.saving.domain.queue

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.owner
import io.projectmagnest.files.FileUrlResolver
import io.projectmagnest.saving.domain.choices.RememberedChoices
import io.projectmagnest.saving.domain.choices.SaveRules
import io.projectmagnest.uploadqueue.QueuedUpload
import io.projectmagnest.uploadqueue.UploadQueue

/** @param rules of the server, to explain a refusal; `null` when they are not known. */
data class QueueContent(val uploads: List<QueuedUpload>, val rules: SaveRules?)

/** The screen with the upload queue (MOB-IMG-12), and the image that is in the library already. */
interface QueueInteractor {
    val content: Flow<QueueContent>
    fun retryNow()

    /** See [UploadQueue.onShown]. */
    fun onShown(isShown: Boolean)
    suspend fun retry(id: String)
    suspend fun saveAnyway(id: String)
    suspend fun delete(id: String)

    /** The large preview at the server's current address. Not to be stored (IMG-03). */
    fun previewUrl(itemId: String): String?
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultQueueInteractor internal constructor(
    private val queue: UploadQueue,
    private val files: FileUrlResolver,
    auth: AuthManager,
    remembered: RememberedChoices,
) : QueueInteractor {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val rules: Flow<SaveRules?> = auth.authState.map { it.owner }.distinctUntilChanged()
        .flatMapLatest { owner -> owner?.let(remembered::of)?.map { it.rules } ?: flowOf(null) }

    override val content: Flow<QueueContent> = combine(queue.uploads, rules, ::QueueContent)
    override fun retryNow() = queue.retryNow()
    override fun onShown(isShown: Boolean) = queue.onShown(isShown)
    override suspend fun retry(id: String) = queue.retry(id)
    override suspend fun saveAnyway(id: String) = queue.saveAnyway(id)
    override suspend fun delete(id: String) = queue.delete(id)
    override fun previewUrl(itemId: String): String? = files.fileUrl("$itemId/preview/medium")
}
