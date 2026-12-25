package io.projectmagnest.network

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import io.projectmagnest.network.dto.ApiResponse
import io.projectmagnest.network.server.NoServerException
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerSwitchedException
import io.projectmagnest.network.support.FakeServerProvider
import io.projectmagnest.network.support.NetworkTestEnv
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The service shape every feature copies (DATA-10 … DATA-16): one endpoint over the example envelope, classified into a sealed
 * result. The JSON bodies also pin the example contract.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ApiCallTest {

    @Serializable
    data class ItemDto(val id: String, val title: String, val status: String, val note: String? = null)

    private sealed interface ItemResult {
        data class Success(val title: String) : ItemResult
        data object SessionExpired : ItemResult
        data class Refused(val code: String?) : ItemResult
        data object Unavailable : ItemResult
        data class Transient(val cause: Throwable?) : ItemResult
    }

    private val servers = FakeServerProvider()

    private fun TestScope.env(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        NetworkTestEnv(StandardTestDispatcher(testScheduler), servers, handler = handler)

    /** The example ladder, as a feature's service would write it. */
    private suspend fun NetworkTestEnv.item(): ItemResult = api.call(
        request = { endpoint("v1", "items", "item-1") },
        onFailure = { ItemResult.Transient(it) },
    ) { r ->
        when (r.status.value) {
            in 200..299 -> ItemResult.Success(r.decode<ApiResponse<ItemDto>>(api.json).data.title)
            HttpStatus.UNAUTHORIZED -> ItemResult.SessionExpired
            HttpStatus.FORBIDDEN -> ItemResult.Refused(r.apiErrorCode(api.json))
            HttpStatus.NOT_FOUND -> ItemResult.Unavailable
            else -> ItemResult.Transient(null)
        }
    }

    private fun MockRequestHandleScope.item(title: String) = respond(
        """{"data":{"id":"item-1","title":"$title","status":"open","updatedAt":"t","note":null},"timestamp":"t"}""",
        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
    )

    @Test
    fun `a 2xx envelope is unwrapped and unknown fields are ignored`() = runTest {
        val env = env { item("Alpha example 1") }

        assertEquals(ItemResult.Success("Alpha example 1"), env.item())
        assertEquals("/v1/items/item-1", env.requests.single().url.encodedPath)
    }

    @Test
    fun `a 2xx with no usable body is transient and never a success with defaults`() = runTest {
        listOf("", "<html>please log in</html>", """{"data":{"unexpected":true}}""").forEach { body ->
            assertIs<ItemResult.Transient>(env { respond(body) }.item(), body)
        }
    }

    @Test
    fun `statuses map to their rungs and the 403 carries its wire code`() = runTest {
        val refusal = """{"error":{"error":"ITEM_NOT_ALLOWED","message":"x","details":[]},"timestamp":"t"}"""
        val expected = mapOf(
            HttpStatusCode.Unauthorized to ItemResult.SessionExpired,
            HttpStatusCode.Forbidden to ItemResult.Refused("ITEM_NOT_ALLOWED"),
            HttpStatusCode.NotFound to ItemResult.Unavailable,
            HttpStatusCode.InternalServerError to ItemResult.Transient(null),
        )

        expected.forEach { (status, result) -> assertEquals(result, env { respond(refusal, status) }.item()) }
    }

    @Test
    fun `a dropped connection is transient with its cause`() = runTest {
        val result = env { throw IOException("connection reset") }.item()

        assertIs<IOException>(assertIs<ItemResult.Transient>(result).cause)
    }

    @Test
    fun `a programming error is not hidden as a failed call`() = runTest {
        assertFailsWith<IllegalStateException> {
            env { item("x") }.api.call(request = {}, onFailure = { ItemResult.Transient(it) }) { error("a bug in the ladder") }
        }
    }

    @Test
    fun `cancellation propagates instead of becoming a failure`() = runTest {
        val started = CompletableDeferred<Unit>()
        val env = env {
            started.complete(Unit)
            awaitCancellation()
        }
        val call = async { env.item() }
        started.await()

        call.cancel()

        assertFailsWith<CancellationException> { call.await() }
        assertTrue(call.isCancelled)
    }

    @Test
    fun `without a server nothing is sent`() = runTest {
        servers.current.value = null
        val env = env { item("x") }

        assertIs<NoServerException>(assertIs<ItemResult.Transient>(env.item()).cause)
        assertTrue(env.requests.isEmpty())
    }

    @Test
    fun `a request of the old server ends at the switch and its answer is never delivered`() = runTest {
        val answer = CompletableDeferred<Unit>()
        var cancelled = false
        val env = env {
            try {
                answer.await()
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            }
            item("of the old server")
        }
        val call = async { env.item() }
        runCurrent()

        servers.current.value = Server("https://other.example.test/")

        assertIs<ServerSwitchedException>(assertIs<ItemResult.Transient>(call.await()).cause)
        assertTrue(cancelled, "the request itself must be cancelled too")
    }

    @Test
    fun `a switch between the answer and its delivery drops the answer`() = runTest {
        val env = env { item("of the old server") }

        val result = env.api.call(request = {}, onFailure = { ItemResult.Transient(it) }) {
            servers.current.value = Server("https://other.example.test/")
            ItemResult.Success("classified for the old server")
        }

        assertIs<ServerSwitchedException>(assertIs<ItemResult.Transient>(result).cause)
    }

    @Test
    fun `another address of the same server does not end its requests`() = runTest {
        servers.current.value = Server("https://home.example.test/", id = "server-1")
        val answer = CompletableDeferred<Unit>()
        val env = env {
            answer.await()
            item("same server")
        }
        val call = async { env.item() }
        runCurrent()

        servers.current.value = Server("https://away.example.test/", id = "server-1")
        answer.complete(Unit)

        assertEquals(ItemResult.Success("same server"), call.await())
    }
}
