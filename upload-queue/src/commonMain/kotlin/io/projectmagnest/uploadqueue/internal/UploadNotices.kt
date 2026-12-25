package io.projectmagnest.uploadqueue.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.owner
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.uploadqueue.AttentionNotice
import io.projectmagnest.uploadqueue.SendingNotice
import io.projectmagnest.uploadqueue.UploadNotifier
import io.projectmagnest.uploadqueue.di.UploadScope
import kotlin.time.Duration.Companion.seconds

/**
 * Decides what the user is told outside of the app: that images are being sent, and once for each image that needs them. Not a word about
 * an image that arrived, or about one that waits.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class UploadNotices internal constructor(
    private val store: UploadStore,
    private val engine: UploadEngine,
    private val auth: AuthManager,
    private val notifier: UploadNotifier,
    @UploadScope private val scope: CoroutineScope,
) : StartupTask {

    /** The user looks at the queue, so nothing in it has to be announced. */
    private val isQueueOpen = MutableStateFlow(false)

    /** Counts the answers to the phone's question: what could not be shown before is worth another try. */
    private val answers = MutableStateFlow(0)

    private val own: Flow<List<Upload>> = combine(store.uploads.filterNotNull(), auth.authState) { uploads, session ->
        uploads.filter { it.owner == session.owner }
    }

    /** `null` while nothing is on its way, also for the moment between two images. */
    private val batch: Flow<SendingNotice?> = flow {
        var ids = emptySet<String>()
        combine(own, engine.running, ::Pair).collect { (uploads, running) ->
            val open = uploads.filter { it.outcome == null }.map { it.id }.toSet()
            ids = if (open.isEmpty()) emptySet() else ids.intersect(uploads.map { it.id }.toSet()) + open
            val notice = if (running == null || running.id !in open) {
                null
            } else {
                val sent = uploads.count { it.id in ids && it.outcome is Outcome.Finished }
                SendingNotice(sent, ids.size, ((ids.size - open.size) * 100 + running.percent) / ids.size)
            }
            emit(notice)
        }
    }.distinctUntilChanged()

    /** Without the short pauses between two images. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val isSending: Flow<Boolean> = batch.map { it != null }.distinctUntilChanged().transformLatest { isSending ->
        if (!isSending) delay(GAP)
        emit(isSending)
    }.distinctUntilChanged()

    override fun start() {
        scope.launch { tellSending() }
        scope.launch { tellAttention() }
    }

    internal fun onQueueShown(isShown: Boolean) {
        isQueueOpen.value = isShown
    }

    internal fun onNotificationsAnswered() = answers.update { it + 1 }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun tellSending() {
        // A single small image is there before anybody could read about it.
        val isWorthTelling = isSending.transformLatest { isSending ->
            if (isSending) delay(SHORT)
            emit(isSending)
        }
        var last: SendingNotice? = null
        combine(isWorthTelling, batch) { isShown, notice ->
            last = if (isShown) notice ?: last else null
            last
        }.distinctUntilChanged().conflate().collect { notice ->
            notifier.showSending(notice)
            // Android drops updates that come faster.
            delay(BETWEEN_UPDATES)
        }
    }

    private suspend fun tellAttention() {
        var shown = emptySet<String>()
        // Also what an earlier run of the app left there.
        var isVisible = true
        combine(own.distinctUntilChanged(), isSending, isQueueOpen, answers) { uploads, isSending, isQueueOpen, _ ->
            Triple(uploads, isSending, isQueueOpen)
        }.collect { (uploads, isSending, isQueueOpen) ->
            val waiting = uploads.filter { it.outcome is Outcome.Duplicate || it.outcome is Outcome.Failed }
            shown = shown.intersect(waiting.map { it.id }.toSet())
            val news = waiting.filter { !it.isTold && it.id !in shown }
            when {
                isQueueOpen || waiting.isEmpty() -> {
                    shown = emptySet()
                    if (isVisible) notifier.showAttention(null)
                    isVisible = false
                }
                // One notification for the whole batch.
                news.isEmpty() || isSending -> return@collect
                else -> {
                    val told = waiting.filter { it.id in shown } + news
                    val notice = AttentionNotice(told.size, areAllSaved = told.all { it.outcome is Outcome.Duplicate })
                    if (!notifier.showAttention(notice)) return@collect
                    shown = told.map { it.id }.toSet()
                    isVisible = true
                }
            }
            if (news.isNotEmpty()) store.update(news.map { it.id }.toSet()) { it.copy(isTold = true) }
        }
    }

    private companion object {
        val GAP = 2.seconds
        val SHORT = 1.seconds
        val BETWEEN_UPDATES = 1.seconds
    }
}
