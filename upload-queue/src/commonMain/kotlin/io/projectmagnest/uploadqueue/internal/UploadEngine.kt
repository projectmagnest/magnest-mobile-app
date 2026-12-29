package io.projectmagnest.uploadqueue.internal

import io.projectmagnest.uploadqueue.UploadSettings
import io.projectmagnest.connectivity.ConnectivityMonitor
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.files.SystemFileSystem
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.auth.owner
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.logging.logTag
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.libcommon.time.TimeSource
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.ImageInspector
import io.projectmagnest.localimages.ImageRenderer
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.uploadqueue.UploadProblem
import io.projectmagnest.uploadqueue.UploadTarget
import io.projectmagnest.uploadqueue.di.UploadScope
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Sends the uploads, one at a time, as long as the app's process lives; [BackgroundUploads] sees to it that it does.
 *
 * An upload may be sent while its own user is signed in and its own server has proved its identity. When one of the two ends, or the upload
 * is deleted, its request ends too. Without an answer, the upload pauses, longer each time, and the next one has its turn; every pause ends
 * when the server is reached anew.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<UploadRound>())
@ContributesIntoSet(AppScope::class, binding = binding<StartupTask>())
class UploadEngine internal constructor(
    private val store: UploadStore,
    private val files: QueueFiles,
    private val sender: ImageSender,
    private val inspector: ImageInspector,
    private val renderer: ImageRenderer,
    private val auth: AuthManager,
    private val servers: ServerProvider,
    private val manager: ServerManager,
    private val background: BackgroundUploads,
    private val settings: UploadSettings,
    monitor: ConnectivityMonitor,
    private val time: TimeSource,
    private val clock: Clock,
    @UploadScope private val scope: CoroutineScope,
) : StartupTask,
    UploadRound {

    internal data class Running(val id: String, val percent: Int)

    /** @param until in [TimeSource]'s milliseconds. */
    private data class Pause(val tries: Int, val until: Long)

    /** What decides who is next. */
    private data class Situation(val pending: List<Upload>, val server: Server?, val pauses: Map<String, Pause>)

    private val logTag = logTag()
    private val mRunning = MutableStateFlow<Running?>(null)
    internal val running: StateFlow<Running?> = mRunning.asStateFlow()

    private val pauses = MutableStateFlow(emptyMap<String, Pause>())
    internal val paused: Flow<Set<String>> = pauses.map { it.keys }.distinctUntilChanged()

    /** "Wi-Fi only" is on, and there is no Wi-Fi; `null` until both are known. */
    private val holdsBack: StateFlow<Boolean?> = combine(settings.wifiOnly, monitor.linkStatus) { wifiOnly, link ->
        wifiOnly?.let { it && !link.onWifi }
    }.stateIn(scope, SharingStarted.Lazily, null)
    internal val isHeldBack: Flow<Boolean> = holdsBack.map { it == true }.distinctUntilChanged()

    /** The server that may be asked right now. */
    private val open: Flow<Server?> = combine(manager.connection, servers.current, holdsBack) { connection, server, holdsBack ->
        server?.takeIf { connection is ServerConnection.Connected && holdsBack == false }
    }

    private val situation: Flow<Situation> = combine(
        store.uploads.filterNotNull(),
        auth.authState,
        open,
        pauses,
    ) { uploads, session, server, pauses ->
        val user = (session as? AuthState.Authenticated)?.owner
        Situation(
            pending = uploads.filter { it.outcome == null && it.owner == user },
            server = server?.takeIf { it.id == user?.serverId },
            pauses = pauses,
        )
    }

    override fun start() {
        scope.launch {
            store.load()
            launch { deleteOthers() }
            launch { deleteOld() }
            launch { planBackground() }
            launch { manager.connection.filter { it is ServerConnection.Connected }.collect { pauses.value = emptyMap() } }
            while (true) sendNext()
        }
    }

    internal fun retryNow() {
        pauses.value = emptyMap()
        if (manager.connection.value is ServerConnection.Unreachable) manager.tryAgain()
        background.schedule(isNew = true)
    }

    override suspend fun run(): Boolean {
        pauses.value = emptyMap()
        val session = auth.authState.first { it != AuthState.Initializing }
        holdsBack.first { it != null }
        // An ended session is no reason to come back: signing in again plans a new round.
        if (session !is AuthState.Authenticated || situation.first().pending.isEmpty()) return false
        // In the background nobody else looks for the server.
        if (manager.connection.value !is ServerConnection.Connected) manager.tryAgain()
        withTimeoutOrNull(LOOKING_FOR_SERVER) { manager.connection.first { it is ServerConnection.Connected } }
        combine(situation, mRunning) { now, running -> running == null && (now.server == null || now.pending.all { it.id in now.pauses }) }
            .first { isIdle -> isIdle }
        return situation.first().pending.isNotEmpty()
    }

    // region sending

    private suspend fun sendNext() {
        val (upload, server) = next()
        mRunning.value = Running(upload.id, 0)
        try {
            val result = whileAllowed(upload) { prepare(upload)?.let { ready -> send(server, ready) } ?: UNREADABLE } ?: return
            settle(upload, result)
        } finally {
            mRunning.value = null
        }
    }

    /** Suspends until there is one. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun next(): Pair<Upload, Server> = situation.transformLatest { now ->
        val server = now.server ?: return@transformLatest
        if (now.pending.isEmpty()) return@transformLatest
        while (true) {
            val at = time.elapsedRealtimeMillis()
            val ready = now.pending.firstOrNull { (now.pauses[it.id]?.until ?: 0) <= at }
            if (ready != null) {
                emit(ready to server)
                return@transformLatest
            }
            delay((now.pending.minOf { now.pauses.getValue(it.id).until } - at).milliseconds)
        }
    }.first()

    /** `null` when the upload was deleted, its user is not signed in any more, or the Wi-Fi it needs is gone. */
    private suspend fun <T : Any> whileAllowed(upload: Upload, block: suspend () -> T): T? = merge<T?>(
        flow { emit(block()) },
        combine(store.uploads, auth.authState, holdsBack) { uploads, session, holdsBack ->
            holdsBack != true && session is AuthState.Authenticated && session.owner == upload.owner &&
                uploads.orEmpty().any { it.id == upload.id }
        }.filter { isAllowed -> !isAllowed }.map { null },
    ).first()

    private suspend fun send(server: Server, upload: Upload): SendResult = sender.send(server, upload) { percent ->
        mRunning.update { it?.copy(percent = percent) }
    }

    /** `null`: the image cannot be read any more. */
    private suspend fun prepare(upload: Upload): Upload? {
        if (!SystemFileSystem.exists(upload.file)) return null
        if (upload.image.format != ImageFormat.HEIC && upload.crop == null) return upload
        // It may be done already: the app can end between the two files. The new one has another size or format than the description says.
        var image = inspector.inspect(upload.file) ?: return null
        val crop = upload.crop.takeIf { image.width == upload.image.width && image.height == upload.image.height }
        if (crop != null || image.format == ImageFormat.HEIC) {
            val draft = files.draftOf(upload)
            val isDrawn = if (crop != null) renderer.crop(upload.file, draft, crop) else renderer.toJpeg(upload.file, draft)
            // Never the whole image instead: the user cut something away.
            if (!isDrawn) return null
            files.replaceImage(upload)
            image = inspector.inspect(upload.file) ?: return null
        }
        store.update(upload.id) { it.copy(image = image, crop = null) }
        return upload.copy(image = image, crop = null)
    }

    private suspend fun settle(upload: Upload, result: SendResult) {
        Reporter.debug("upload: ${result::class.simpleName}", where = logTag)
        val isStored = when (result) {
            is SendResult.Saved -> {
                renderer.thumbnail(upload.file, files.smallOf(upload), THUMBNAIL_SIDE)
                store.update(upload.id) { it.copy(outcome = Outcome.Finished(clock.now(), result.itemId)) }
            }
            is SendResult.Duplicate -> store.update(upload.id) { it.copy(outcome = Outcome.Duplicate(result.itemId, result.collectionId)) }
            is SendResult.Refused -> store.update(upload.id) { it.copy(outcome = Outcome.Failed(result.problem)) }
            SendResult.CollectionGone ->
                store.update(upload.id) {
                    it.copy(target = UploadTarget(), missingCollection = it.target.collectionName, missingSection = null)
                }
            SendResult.SectionGone ->
                store.update(upload.id) { it.copy(target = it.target.withoutSection(), missingSection = it.target.sectionName) }
            is SendResult.NotNow -> return pause(upload.id, result.after)
        }
        // Without room for the result the same image would be sent again at once, without end.
        if (isStored) pauses.update { it - upload.id } else pause(upload.id, null)
    }

    private fun pause(id: String, wanted: Duration?) = pauses.update { all ->
        val tries = (all[id]?.tries ?: 0) + 1
        val pause = wanted ?: (FIRST_PAUSE * (1 shl (tries - 1).coerceAtMost(MOST_DOUBLINGS)))
        all + (id to Pause(tries, time.elapsedRealtimeMillis() + pause.coerceIn(FIRST_PAUSE, LONGEST_PAUSE).inWholeMilliseconds))
    }

    // endregion

    /** Somebody else signed in, and was asked before (MOB-CONN-9). Only then: a session that cannot be read is no reason to delete. */
    private suspend fun deleteOthers(): Nothing = auth.authState.collect { session ->
        val user = (session as? AuthState.Authenticated)?.owner ?: return@collect
        if (store.uploads.value.orEmpty().any { it.owner != user }) store.delete { it.owner != user }
    }

    private suspend fun deleteOld() = store.uploads.filterNotNull().map { uploads ->
        uploads.mapNotNull { (it.outcome as? Outcome.Finished)?.at }.minOrNull()
    }.distinctUntilChanged().filterNotNull().collectLatest { oldest ->
        delay(oldest + KEPT - clock.now())
        store.delete { upload -> (upload.outcome as? Outcome.Finished)?.let { it.at + KEPT <= clock.now() } == true }
    }

    /** After every start, whenever something new has to be sent, and when it may use other networks than before. */
    private suspend fun planBackground() {
        var known: Set<Pair<SessionOwner, String>>? = null
        var knownWifiOnly: Boolean? = null
        val pending = situation.map { now -> now.pending.map { it.owner to it.id }.toSet() }.distinctUntilChanged()
        combine(pending, settings.wifiOnly.filterNotNull(), ::Pair).collect { (pending, wifiOnly) ->
            val hasOtherRules = known != null && wifiOnly != knownWifiOnly
            if ((pending - known.orEmpty()).isNotEmpty() ||
                (hasOtherRules && pending.isNotEmpty())
            ) {
                background.schedule(isNew = known != null)
            }
            known = pending
            knownWifiOnly = wifiOnly
        }
    }

    private companion object {
        val UNREADABLE = SendResult.Refused(UploadProblem.UNREADABLE)
        val FIRST_PAUSE = 5.seconds
        val LONGEST_PAUSE = 60.seconds
        const val MOST_DOUBLINGS = 4
        val LOOKING_FOR_SERVER = 20.seconds
        val KEPT = 1.days
        const val THUMBNAIL_SIDE = 256
    }
}
