package io.projectmagnest.uploadqueue.internal

import io.projectmagnest.localimages.CropRect
import io.projectmagnest.uploadqueue.UploadSettings
import io.projectmagnest.uploadqueue.UploadNotifier
import io.projectmagnest.uploadqueue.SendingNotice
import io.projectmagnest.uploadqueue.AttentionNotice
import io.projectmagnest.connectivity.LinkStatus
import io.projectmagnest.connectivity.ConnectivityMonitor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.writeString
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.coretesting.TestDispatcherProvider
import io.projectmagnest.files.local.NoBackupFolder
import io.projectmagnest.libcommon.time.TimeSource
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.ImageInspector
import io.projectmagnest.localimages.ImageRenderer
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import io.projectmagnest.uploadqueue.NewBatch
import io.projectmagnest.uploadqueue.NewUpload
import io.projectmagnest.uploadqueue.SaveQuality
import io.projectmagnest.uploadqueue.UploadTarget
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** Counts, and fails at the call the test chooses, like a phone that turns off or has no room. */
internal class FakeSync : FileSync {
    var calls = 0
    var failsAt = -1
    override fun sync(path: Path) {
        if (calls++ == failsAt) throw IOException("no room")
    }
}

internal fun queueFiles(root: Path, sync: FileSync) = QueueFiles(
    object : NoBackupFolder {
        override val path = root
    },
    sync,
    Json { ignoreUnknownKeys = true },
)

internal class FakeAuth : AuthManager {
    override val authState = MutableStateFlow<AuthState>(AuthState.Authenticated("key", "alex"))
    override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) = Unit
    override suspend fun signOut() = Unit
    override suspend fun forget(serverId: String) = Unit
}

/** Connected at home until the test says otherwise. */
internal class FakeServer :
    ServerManager,
    ServerProvider {
    val home = Server("http://192.168.1.2/", "key")
    override val current = MutableStateFlow<Server?>(home)
    override val connection = MutableStateFlow(connected())
    override val addresses = MutableStateFlow(emptyList<ServerAddress>())
    var tries = 0

    fun connected(): ServerConnection = ServerConnection.Connected(ServerAddress.ofBaseUrl(home.baseUrl)!!, home)
    fun lose() {
        connection.value = ServerConnection.Unreachable(offline = false, attempts = emptyList())
    }
    override suspend fun connect(address: ServerAddress, identityKey: String) = Unit
    override suspend fun add(address: ServerAddress, identityKey: String) = true
    override suspend fun remove(address: ServerAddress) = Unit
    override suspend fun move(address: ServerAddress, by: Int) = Unit
    override suspend fun forget() = Unit
    override fun tryAgain() {
        tries++
    }
}

/** Gives [answers] in turn, then a [SendResult.Saved]. */
internal class FakeSender : ImageSender {
    data class Request(val server: Server, val upload: Upload)

    val requests = mutableListOf<Request>()
    val answers = ArrayDeque<SendResult>()

    /** While it is set, requests wait for it. */
    var gate: CompletableDeferred<Unit>? = null
    var progress: (Int) -> Unit = {}
    var ended = 0

    override suspend fun send(server: Server, upload: Upload, onProgress: (Int) -> Unit): SendResult {
        requests += Request(server, upload)
        progress = onProgress
        try {
            gate?.await()
        } finally {
            ended++
        }
        return answers.removeFirstOrNull() ?: SendResult.Saved("item")
    }
}

/** A file that holds "heic" is a HEIC image, any other one a JPEG. All of them are 4 x 3, except for one that was cropped. */
internal class FakeImages :
    ImageInspector,
    ImageRenderer {
    var canRead = true
    val crops = mutableListOf<CropRect>()
    override suspend fun inspect(file: Path): LocalImage {
        val size = SystemFileSystem.metadataOrNull(file)!!.size
        val side = if (size == CROPPED.length.toLong()) 2 else null
        return LocalImage(if (size == 4L) ImageFormat.HEIC else ImageFormat.JPEG, size, side ?: 4, side ?: 3, isAnimated = false)
    }
    override suspend fun thumbnail(source: Path, target: Path, side: Int) = write(target, "small")
    override suspend fun toJpeg(source: Path, target: Path) = canRead && write(target, "converted")
    override suspend fun crop(source: Path, target: Path, crop: CropRect): Boolean {
        crops += crop
        return canRead && write(target, CROPPED)
    }
    private fun write(target: Path, text: String): Boolean {
        SystemFileSystem.sink(target).buffered().use { it.writeString(text) }
        return true
    }
}

internal const val CROPPED = "the part"

internal class FakeBackground : BackgroundUploads {
    val plans = mutableListOf<Boolean>()
    override fun schedule(isNew: Boolean) {
        plans += isNew
    }
}

internal class FakeUploadSettings : UploadSettings {
    override val wifiOnly = MutableStateFlow<Boolean?>(false)
    override suspend fun setWifiOnly(isOn: Boolean) {
        wifiOnly.value = isOn
    }
}

internal class FakeNotifier : UploadNotifier {
    val sending = mutableListOf<SendingNotice?>()
    val attention = mutableListOf<AttentionNotice?>()
    override suspend fun showSending(notice: SendingNotice?) {
        sending += notice
    }
    var isAllowed = true
    override suspend fun showAttention(notice: AttentionNotice?): Boolean {
        if (isAllowed) attention += notice
        return isAllowed
    }
}

/** The queue as the app builds it, over real files. A second one with the same [root] is the app after a restart. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class UploadTestEnv(private val test: TestScope, private val root: Path) {
    val auth = FakeAuth()
    val server = FakeServer()
    val sender = FakeSender()
    val images = FakeImages()
    val background = FakeBackground()
    val sync = FakeSync()
    val clock = object : Clock {
        override fun now() = Instant.fromEpochSeconds(1_000_000) + test.testScheduler.currentTime.milliseconds
    }
    private val time = object : TimeSource {
        override fun elapsedRealtimeMillis() = test.testScheduler.currentTime
    }
    val settings = FakeUploadSettings()
    val link = MutableStateFlow(LinkStatus(connected = true, onWifi = true))
    private val monitor = object : ConnectivityMonitor {
        override val linkStatus = link
    }
    private val files = queueFiles(root, sync)
    val store = UploadStore(files, TestDispatcherProvider(StandardTestDispatcher(test.testScheduler)), clock)
    val engine = UploadEngine(
        store, files, sender, images, images, auth, server, server, background, settings, monitor, time, clock, test.backgroundScope,
    )
    val notifier = FakeNotifier()
    val notices = UploadNotices(store, engine, auth, notifier, test.backgroundScope)
    val queue = DefaultUploadQueue(store, engine, auth, server, notices)

    suspend fun save(
        vararg contents: String,
        owner: String = "alex",
        target: UploadTarget = UploadTarget(
            "m",
            "Mountains",
        ),
        crop: CropRect? = null,
    ): Boolean {
        val folder = Path(root, "drafts", "${contents.contentHashCode()}")
        SystemFileSystem.createDirectories(folder)
        val uploads = contents.mapIndexed { index, text ->
            val file = Path(folder, "$index")
            SystemFileSystem.sink(file).buffered().use { it.writeString(text) }
            NewUpload("$index", images.inspect(file), text, crop = crop)
        }
        return queue.add(folder, NewBatch(SessionOwner("key", owner), target, SaveQuality.ORIGINAL, uploads))
    }
}
