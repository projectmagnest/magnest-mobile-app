package io.projectmagnest.content.internal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.content.CompressionSummary
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ContentSession
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.RunningCompression
import io.projectmagnest.content.di.ContentScope
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

sealed interface StartResult {
    /** @param originals what the server found to compress. */
    data class Started(val originals: Int) : StartResult

    /** @param before the runs there were before, to look for a new one later. */
    data class Failed(val reason: EditFailure, val before: Set<String> = emptySet()) : StartResult
}

/**
 * The server compresses many images in the background; the phone starts that and looks how it goes, only while the app is in front
 * (CORE-COMP-4). Runs that go on or ended together have one summary, also those started in the web app or before the app was closed.
 */
@Inject
@SingleIn(AppScope::class)
class CompressionRuns internal constructor(
    private val calls: CompressionCalls,
    private val changes: ContentChanges,
    private val session: ContentSession,
    private val foreground: AppForegroundWatch,
    @param:ContentScope private val scope: CoroutineScope,
) {
    private val mRunning = MutableStateFlow<RunningCompression?>(null)
    val running: StateFlow<RunningCompression?> = mRunning.asStateFlow()

    /** The images of the runs this phone started. */
    private val own = MutableStateFlow(emptyMap<String, Set<String>>())

    /** Runs seen going whose end nobody has heard of here. */
    private val watched = MutableStateFlow(emptySet<String>())

    /** Their summary was shown; the server may not know yet. */
    private val told = MutableStateFlow(emptySet<String>())

    /** While several groups are being sent, the first may be done already: no summary before all are on their way. */
    private val sending = MutableStateFlow(Sending())

    /** @param times how often something was sent, so that also the quickest start is noticed. */
    private data class Sending(val now: Int = 0, val times: Int = 0)

    private data class Look(val owner: Any?, val times: Int, val sent: Int, val canAsk: Boolean)

    suspend fun follow(onFinished: (CompressionSummary) -> Unit) {
        var owner: Any? = null
        combine(
            session.source.map { it?.owner },
            session.contact,
            foreground.isForeground,
            sending,
        ) { now, contact, isInFront, sending ->
            val canAsk = now != null && contact.times > 0 && !contact.isLost && isInFront && sending.now == 0
            Look(now, contact.times, sending.times, canAsk)
        }.distinctUntilChanged().collectLatest { look ->
            if (look.owner != owner) {
                owner = look.owner
                mRunning.value = null
                watched.value = emptySet()
                own.value = emptyMap()
            }
            if (look.canAsk) {
                watch(onFinished)
            } else if (sending.value.now == 0) {
                mRunning.value = null
            }
        }
    }

    private suspend fun watch(onFinished: (CompressionSummary) -> Unit) {
        while (true) {
            val answer = calls.runs()
            if (answer is EditAnswer.Done) {
                val (known, open) = answer.value.partition { it.id in told.value }
                markSeen(known.map { it.id })
                if (open.all { it.isFinished }) return conclude(open, watched.value - answer.value.mapTo(HashSet()) { it.id }, onFinished)
                watched.update { it + open.map(CompressionRun::id) }
                mRunning.value = RunningCompression(open.sumOf { it.done }, open.sumOf { it.total })
            } else if (answer is EditAnswer.Refused || mRunning.value == null) {
                mRunning.value = null
                return
            }
            delay(ASK_AGAIN)
        }
    }

    /** @param elsewhere they ended too, and another device has shown their summary. */
    private fun conclude(finished: List<CompressionRun>, elsewhere: Set<String>, onFinished: (CompressionSummary) -> Unit) {
        mRunning.value = null
        val ended = finished.map { it.id } + elsewhere
        if (ended.isEmpty()) return
        val images = ended.map { own.value[it] }
        own.update { it - ended.toSet() }
        watched.value = emptySet()
        told.update { it + finished.map(CompressionRun::id) }
        // Which images another device chose, the server does not tell.
        changes.onFilesOutdated(if (images.any { it == null }) null else images.flatMap { it.orEmpty() })
        if (finished.isNotEmpty()) onFinished(finished.map { it.result }.reduce { sum, next -> sum + next })
        markSeen(finished.map { it.id })
        changes.onChanged()
    }

    /** It outlives [watch], which starts again with every change. What is lost is sent again the next time the server lists it. */
    private fun markSeen(ids: List<String>) {
        if (ids.isNotEmpty()) scope.launch { ids.forEach { calls.markSeen(it) } }
    }

    /** Several [start] belong together. */
    suspend fun <T> together(send: suspend () -> T): T {
        sending.update { it.copy(now = it.now + 1) }
        try {
            return send()
        } finally {
            sending.update { Sending(it.now - 1, it.times + 1) }
        }
    }

    /** At most as many as the server takes at once. After a lost answer it looks for a new run, and sends again at once only if there is none. */
    suspend fun start(ids: List<String>): StartResult {
        val before = when (val answer = calls.runs()) {
            is EditAnswer.Done -> answer.value.mapTo(HashSet()) { it.id }
            is EditAnswer.Refused -> return StartResult.Failed(EditFailure(answer.failure))
            EditAnswer.Lost -> return StartResult.Failed(EditFailure(ListFailure.Unavailable))
        }
        repeat(2) {
            when (val answer = calls.startRun(ids)) {
                is EditAnswer.Done -> return started(answer.value, ids)
                is EditAnswer.Refused -> return StartResult.Failed(EditFailure(answer.failure))
                EditAnswer.Lost -> when (val runs = calls.runs()) {
                    is EditAnswer.Done -> runs.value.newOne(ids, before)?.let { return started(it, ids) }
                    else -> return StartResult.Failed(EditFailure(ListFailure.Unavailable, isKnown = false), before)
                }
            }
        }
        return StartResult.Failed(EditFailure(ListFailure.Unavailable))
    }

    private fun List<CompressionRun>.newOne(ids: List<String>, before: Set<String>) =
        firstOrNull { it.id !in before && it.id !in own.value && it.total <= ids.size }

    private fun started(run: CompressionRun, ids: List<String>): StartResult {
        own.update { it + (run.id to ids.toSet()) }
        watched.update { it + run.id }
        // From now on, any of them may be replaced.
        changes.onFilesOutdated(ids)
        return StartResult.Started(run.total)
    }

    /** Whether a [start] with an unknown outcome did it; `null` when the server cannot be asked. */
    suspend fun isStarted(ids: List<String>, before: Set<String>): Boolean? {
        val answer = calls.runs() as? EditAnswer.Done ?: return null
        if (isToldSince(before)) return true
        return answer.value.newOne(ids, before)?.let { started(it, ids) } != null
    }

    /** It is even finished, and its summary was shown. */
    fun isToldSince(before: Set<String>): Boolean = (told.value - before).isNotEmpty()

    private operator fun CompressionSummary.plus(other: CompressionSummary) = CompressionSummary(
        compressed + other.compressed,
        skipped + other.skipped,
        failed + other.failed,
        freedBytes + other.freedBytes,
    )

    private companion object {
        val ASK_AGAIN = 3.seconds
    }
}
