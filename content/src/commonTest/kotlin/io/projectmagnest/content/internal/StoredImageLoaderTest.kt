package io.projectmagnest.content.internal

import io.ktor.client.plugins.HttpTimeout
import io.projectmagnest.content.ImageConversion
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.projectmagnest.content.ListFailure
import io.projectmagnest.network.server.Server
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class StoredImageLoaderTest {

    private val target = Path(SystemTemporaryDirectory, "loader-test-${Random.nextLong()}")
    private var url = ""

    private suspend fun load(status: Int, body: ByteArray, length: Int? = null, to: ImageConversion? = null): ListFailure? {
        val engine = MockEngine { request ->
            url = request.url.toString()
            if (status == 0) throw IOException("lost")
            respond(body, HttpStatusCode.fromValue(status), length?.let { headersOf(HttpHeaders.ContentLength, "$it") } ?: headersOf())
        }
        return HttpClient(engine) { install(HttpTimeout) }
            .loadFile(Server("http://nas/magnest/", "key"), "a b", target, Json { ignoreUnknownKeys = true }, to)
    }

    @AfterTest
    fun cleanUp() = SystemFileSystem.delete(target, mustExist = false)

    @Test
    fun `the file arrives as it is`() = runTest {
        val bytes = Random.nextBytes(200_000)

        assertEquals(null, load(200, bytes, bytes.size))
        assertEquals("http://nas/magnest/api/v1/items/a%20b/file", url)
        assertContentEquals(bytes, SystemFileSystem.source(target).buffered().use { it.readByteArray() })
    }

    @Test
    fun `another format is asked for by its name`() = runTest {
        assertEquals(null, load(200, ByteArray(10), to = ImageConversion.JPEG))
        assertEquals("http://nas/magnest/api/v1/items/a%20b/download?format=jpeg", url)
    }

    @Test
    fun `half a file is no file`() = runTest {
        assertEquals(ListFailure.Unavailable, load(200, ByteArray(10), length = 20))
    }

    @Test
    fun `refusals are told apart`() = runTest {
        suspend fun refused(status: Int, code: String) = load(status, """{"code":"$code"}""".encodeToByteArray())

        assertEquals(ListFailure.Gone, refused(404, "content.item-not-found"))
        assertEquals(ListFailure.NotAllowed, refused(403, "auth.scope-missing"))
        assertEquals(ListFailure.SessionExpired, refused(401, "auth.token-invalid"))
        assertEquals(ListFailure.Unavailable, refused(503, ""))
        assertEquals(ListFailure.Unavailable, load(0, ByteArray(0)))
    }
}
