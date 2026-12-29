package io.projectmagnest.saving.domain

import kotlinx.coroutines.flow.flow
import io.projectmagnest.saving.domain.choices.SaveSections
import io.projectmagnest.saving.domain.choices.SaveSection
import io.projectmagnest.content.SectionsResult
import io.projectmagnest.content.SectionLists
import io.projectmagnest.content.Section
import io.projectmagnest.content.ContentSession
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.owner
import io.projectmagnest.content.CollectionEditor
import io.projectmagnest.content.CollectionTexts
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.saving.domain.choices.RememberedChoices
import io.projectmagnest.saving.domain.choices.SaveChoices
import io.projectmagnest.saving.domain.choices.SaveChoicesService
import io.projectmagnest.saving.domain.choices.SaveCollection
import io.projectmagnest.saving.domain.choices.SaveServer
import io.projectmagnest.saving.domain.draft.DraftImage
import io.projectmagnest.saving.domain.draft.DraftResult
import io.projectmagnest.saving.domain.draft.Drafts
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.uploadqueue.NewBatch
import io.projectmagnest.uploadqueue.NewUpload
import io.projectmagnest.uploadqueue.SaveQuality
import io.projectmagnest.uploadqueue.UploadQueue
import io.projectmagnest.uploadqueue.UploadTarget

@Inject
@ContributesBinding(AppScope::class)
class DefaultSavingInteractor internal constructor(
    private val auth: AuthManager,
    private val drafts: Drafts,
    private val remembered: RememberedChoices,
    private val service: SaveChoicesService,
    private val editor: CollectionEditor,
    private val sectionLists: SectionLists,
    private val session: ContentSession,
    private val queue: UploadQueue,
    private val notificationQuestion: NotificationQuestion,
    serverManager: ServerManager,
) : SavingInteractor {

    override suspend fun isConnected(): Boolean = auth.authState.first { it != AuthState.Initializing }.owner != null

    override fun newDraft(): String = drafts.new()

    override suspend fun copy(draft: String, index: Int, address: String): DraftResult = drafts.copy(draft, index, address)

    override fun discard(draft: String) = drafts.discard(draft)

    override suspend fun shouldAskForNotifications(): Boolean = notificationQuestion.take()

    override fun onNotificationsAnswered() = queue.onNotificationsAnswered()

    @OptIn(ExperimentalCoroutinesApi::class)
    override val choices: Flow<SaveChoices> =
        auth.authState.map { it.owner }.distinctUntilChanged().flatMapLatest { owner -> owner?.let(remembered::of) ?: emptyFlow() }

    override val server: Flow<SaveServer> = combine(auth.authState, serverManager.connection) { session, connection ->
        when {
            session is AuthState.Unauthenticated -> SaveServer.SIGNED_OUT
            connection is ServerConnection.Connected -> SaveServer.ANSWERS
            connection is ServerConnection.Unreachable -> SaveServer.UNREACHABLE
            else -> SaveServer.UNKNOWN
        }
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun sections(collectionId: String): Flow<SaveSections> =
        combine(session.knowsSections, server.map { it == SaveServer.ANSWERS }, ::Pair).distinctUntilChanged()
            .flatMapLatest { (knowsSections, canAsk) ->
                flow {
                    if (!knowsSections) return@flow emit(SaveSections(emptyList(), isCurrent = true))
                    sectionLists.kept(collectionId).first()?.let { emit(SaveSections(it.toChoices(), isCurrent = false)) }
                    val answer = if (canAsk) sectionLists.sections(collectionId) else null
                    if (answer is SectionsResult.Loaded) emit(SaveSections(answer.sections.toChoices(), isCurrent = true))
                }
            }

    private fun List<Section>.toChoices() = map { SaveSection(it.id, it.name) }

    override suspend fun refresh(): Boolean = coroutineScope {
        val owner = auth.authState.value.owner ?: return@coroutineScope false
        val rules = async { service.rules() }
        val collections = service.collections()
        val newRules = rules.await()
        // Somebody else may have signed in meanwhile.
        if (auth.authState.value.owner != owner) return@coroutineScope false
        remembered.update(owner) { copy(collections = collections ?: this.collections, rules = newRules ?: this.rules) }
        collections != null && newRules != null
    }

    override suspend fun createCollection(name: String): SaveCollectionResult {
        val owner = auth.authState.value.owner
        val result = editor.createCollection(CollectionTexts(name))
        if (result is SaveCollectionResult.Saved && owner != null) {
            val new = SaveCollection(result.collection.id, result.collection.name)
            remembered.update(owner) { copy(collections = listOf(new) + collections) }
        }
        return result
    }

    override suspend fun save(
        draft: String,
        images: List<DraftImage>,
        collection: SaveCollection?,
        section: SaveSection?,
        quality: SaveQuality,
    ): Boolean =
        withContext(NonCancellable) {
            val owner = auth.authState.value.owner ?: return@withContext false
            val uploads = images.map { NewUpload(it.file.name, it.image, it.name, it.screenshot, it.crop) }
            val batch = NewBatch(owner, UploadTarget(collection?.id, collection?.name, section?.id, section?.name), quality, uploads)
            val isSaved = drafts.handOver(draft) { folder -> queue.add(folder, batch) }
            if (isSaved) remembered.update(owner) { copy(lastCollectionId = collection?.id, lastQuality = quality) }
            isSaved
        }
}
