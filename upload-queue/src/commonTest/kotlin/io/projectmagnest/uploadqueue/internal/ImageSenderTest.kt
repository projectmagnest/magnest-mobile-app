package io.projectmagnest.uploadqueue.internal

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.localimages.ImageFormat
import io.projectmagnest.localimages.LocalImage
import io.projectmagnest.localimages.Screenshot
import io.projectmagnest.network.server.Server
import io.projectmagnest.uploadqueue.SaveQuality
import io.projectmagnest.uploadqueue.UploadProblem
import io.projectmagnest.uploadqueue.UploadTarget
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Every row of the server's answers. */
class ImageSenderTest {

    private val file = Path(SystemTemporaryDirectory, "sender-test-${Random.nextLong()}")
    private val bytes = Random.nextBytes(200_000)
    private val json = Json { ignoreUnknownKeys = true }
    private val upload = Upload(
        "d/0",
        "the-key",
        SessionOwner("key", "alex"),
        UploadTarget("m", "Mountains"),
        SaveQuality.COMPRESSED,
        LocalImage(ImageFormat.PNG, bytes.size.toLong(), 4, 3, isAnimated = false),
        "Shot & more.png",
        file,
        Instant.fromEpochSeconds(0),
    )
    private var url = ""
    private var key: String? = null
    private var length: Long? = null
    private var body = ByteArray(0)

    private suspend fun send(status: Int, answer: String = "", upload: Upload = this.upload, retryAfter: String? = null): SendResult {
        SystemFileSystem.sink(file).buffered().use { it.write(bytes) }
        val engine = MockEngine { request ->
            url = request.url.toString()
            key = request.headers["Idempotency-Key"]
            length = request.body.contentLength
            body = request.body.toByteArray()
            if (status == 0) throw IOException("lost")
            respond(answer, HttpStatusCode.fromValue(status), retryAfter?.let { headersOf(HttpHeaders.RetryAfter, it) } ?: headersOf())
        }
        return HttpClient(engine) { install(HttpTimeout) }.sendImage(Server("http://nas/magnest/", "key"), upload, json) { percents += it }
    }

    private val percents = mutableListOf<Int>()

    private suspend fun problem(status: Int, code: String) = send(status, """{"code":"$code"}""")

    @AfterTest
    fun cleanUp() = SystemFileSystem.delete(file, mustExist = false)

    @Test
    fun `the file goes as it is with the key and the choices`() = runTest {
        send(500)

        assertEquals("http://nas/magnest/api/v1/images?mode=compressed&collectionId=m&fileName=Shot+%26+more.png", url)
        assertEquals("the-key", key)
        assertEquals(bytes.size.toLong(), length)
        assertContentEquals(bytes, body)
        assertEquals(percents.distinct().sorted(), percents)
        assertEquals(100, percents.last())
    }

    @Test
    fun `a screenshot says so and names its app when it is known`() = runTest {
        send(500, upload = upload.copy(screenshot = Screenshot("One UI Home")))
        assertEquals("One UI Home", Url(url).parameters["screenshotApp"])
        assertEquals("true", Url(url).parameters["screenshot"])

        send(500, upload = upload.copy(screenshot = Screenshot(null)))
        assertEquals("true", Url(url).parameters["screenshot"])
        assertEquals(null, Url(url).parameters["screenshotApp"])
    }

    @Test
    fun `save anyway and unsorted`() = runTest {
        send(500, upload = upload.copy(savesDuplicate = true, target = UploadTarget(), quality = SaveQuality.ORIGINAL, name = null))

        assertEquals("http://nas/magnest/api/v1/images?mode=original&duplicates=save", url)
    }

    @Test
    fun `a duplicate brings the item`() = runTest {
        val answer = """{"duplicateOf":{"itemId":"i","savedAt":"2026-12-25T10:00:00Z"}}"""
        assertEquals(SendResult.Duplicate("i"), send(200, answer))
    }

    /** CORE-HID-5. */
    @Test
    fun `a hidden duplicate brings its collection too`() = runTest {
        val answer = """{"duplicateOf":{"itemId":"i","savedAt":"2026-12-25T10:00:00Z","collectionId":"h"}}"""
        assertEquals(SendResult.Duplicate("i", collectionId = "h"), send(200, answer))
    }

    @Test
    fun `refusals about the image are final`() = runTest {
        assertEquals(SendResult.Refused(UploadProblem.TOO_LARGE), problem(422, "storage.image-too-large"))
        assertEquals(SendResult.Refused(UploadProblem.TOO_MANY_PIXELS), problem(422, "storage.image-too-many-pixels"))
        assertEquals(SendResult.Refused(UploadProblem.NOT_SUPPORTED), problem(422, "storage.image-unsupported"))
        assertEquals(SendResult.Refused(UploadProblem.UNREADABLE), problem(422, "storage.image-unreadable"))
        assertEquals(SendResult.Refused(UploadProblem.DISK_FULL), problem(409, "storage.disk-full"))
        assertEquals(SendResult.Refused(UploadProblem.REFUSED), problem(403, "auth.scope-missing"))
        assertEquals(SendResult.Refused(UploadProblem.TOO_LARGE), send(413, "<html>nginx</html>"))
    }

    @Test
    fun `a missing collection counts only when one was chosen`() = runTest {
        val gone = """{"code":"content.collection-not-found"}"""
        assertEquals(SendResult.CollectionGone, send(404, gone))
        assertEquals(SendResult.Refused(UploadProblem.REFUSED), send(404, gone, upload.copy(target = UploadTarget())))
    }

    @Test
    fun `the section goes along and may be missing on its own`() = runTest {
        val inPeaks = upload.copy(target = UploadTarget("m", "Mountains", "p", "Peaks"))
        val gone = """{"code":"content.section-not-found"}"""
        assertEquals(SendResult.SectionGone, send(404, gone, inPeaks))
        assertEquals("m" to "p", Url(url).parameters["collectionId"] to Url(url).parameters["sectionId"])
        assertEquals(SendResult.CollectionGone, send(404, """{"code":"content.collection-not-found"}""", inPeaks))
        assertEquals(SendResult.Refused(UploadProblem.REFUSED), send(404, gone))
    }

    @Test
    fun `everything that says nothing about the image is tried again`() = runTest {
        assertEquals(SendResult.NotNow(), send(0))
        assertEquals(SendResult.NotNow(), send(502, "<html>bad gateway</html>"))
        assertEquals(SendResult.NotNow(), problem(503, "server.updating"))
        assertEquals(SendResult.NotNow(), problem(401, "auth.token-invalid"))
        assertEquals(SendResult.NotNow(), send(404, "<html>not here</html>"))
        assertEquals(SendResult.NotNow(), send(200, "<html>Welcome to the hotel</html>"))
        assertEquals(SendResult.NotNow(), send(200, "{}"))
        assertEquals(SendResult.NotNow(7.seconds), send(409, """{"code":"content.upload-in-progress"}""", retryAfter = "7"))
    }

    @Test
    fun `an image that is gone from the phone is no crash`() = runTest {
        assertEquals(SendResult.NotNow(), send(200, upload = upload.copy(file = Path("$file-missing"))))
    }
}
