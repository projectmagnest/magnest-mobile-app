package io.projectmagnest.network.di

import io.ktor.client.request.put
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeout
import io.projectmagnest.coretesting.TestDispatcherProvider
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** MOB-CONN-8: after a change of the network no old connection is used again. Real sockets, because that is what it is about. */
class OkHttpConnectionsTest {

    private val connections = OkHttpConnections(TestDispatcherProvider(Dispatchers.IO))
    private val http = HttpClient(connections.createEngine())
    private val accepted = AtomicInteger()
    private val lost = AtomicInteger()
    private val hangs = CompletableDeferred<Unit>()
    private val server = ServerSocket(0)

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                accepted.incrementAndGet()
                thread(isDaemon = true) { runCatching { answer(socket) } }
            }
        }
    }

    /** Keeps the connection open, as a server does. `/hang` is never answered, and `/lost` loses the connection instead of an answer. */
    private fun answer(socket: Socket) {
        val reader = socket.getInputStream().bufferedReader()
        while (true) {
            val request = reader.readLine() ?: return
            while (reader.readLine().isNotEmpty()) Unit
            if ("/lost" in request) {
                lost.incrementAndGet()
                socket.close()
                return
            }
            if ("/hang" in
                request
            ) {
                hangs.complete(Unit)
            } else {
                socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok".toByteArray())
            }
        }
    }

    private suspend fun get(path: String) = http.get("http://localhost:${server.localPort}$path").bodyAsText()

    @AfterTest
    fun tearDown() {
        http.close()
        server.close()
    }

    @Test
    fun `an idle connection is reused until connections are dropped`() = runBlocking {
        get("/")
        get("/")
        assertEquals(1, accepted.get())

        connections.dropAll()

        assertEquals("ok", get("/"))
        assertEquals(2, accepted.get())
    }

    @Test
    fun `a change whose answer is lost is not sent again behind the app's back`() = runBlocking {
        get("/")
        assertTrue(runCatching { http.put("http://localhost:${server.localPort}/lost") }.isFailure)
        assertEquals(1, lost.get())
    }

    @Test
    fun `reading may be tried again`() = runBlocking {
        get("/")
        assertTrue(runCatching { get("/lost") }.isFailure)
        assertTrue(lost.get() > 1)
    }

    @Test
    fun `a request that hangs on an old connection ends at once`() = runBlocking {
        supervisorScope {
            val hanging = async(Dispatchers.IO) { runCatching { get("/hang") } }
            hangs.await()

            connections.dropAll()

            assertTrue(withTimeout(5_000) { hanging.await() }.isFailure)
        }
    }
}
