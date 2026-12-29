package io.projectmagnest.content.internal

import kotlin.time.Instant
import io.projectmagnest.uploadqueue.UploadState
import io.projectmagnest.libcommon.lifecycle.AppForegroundWatch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.SessionOwner
import io.projectmagnest.content.ContentChanges
import io.projectmagnest.content.ContentSource
import io.projectmagnest.content.ServerContact
import io.projectmagnest.network.server.Server
import io.projectmagnest.server.ApiVersion
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultContentSessionTest {

    private val auth = FakeAuth(Alex.signedIn())
    private val servers = FakeServers()
    private val manager = FakeServerManager()
    private val uploads = FakeUploadQueue()
    private val changes = ContentChanges()
    private val foreground = object : AppForegroundWatch {
        override val isForeground = MutableStateFlow(true)
    }

    private val version = object : ServerVersion {
        override val api = MutableStateFlow<ApiVersion?>(null)
    }

    private fun session() = DefaultContentSession(manager, servers, auth, uploads, foreground, changes, version)

    @Test
    fun `sections and hiding are offered from API 1_5 on`() = runTest {
        val knowsSections = session().knowsSections
        val expected = mapOf(null to false, "1.4.0" to false, "1.5.0" to true, "1.12.3" to true, "2.0.0" to true)

        assertEquals(
            expected.values.toList(),
            expected.keys.map {
                version.api.value = it?.let(ApiVersion::parse)
                knowsSections.first()
            },
        )
    }

    @Test
    fun `content belongs to the user whose session is live or ended by itself`() = runTest {
        val source = session().source

        assertEquals(ContentSource(Alex, "http://192.168.1.20/"), source.first())
        auth.authState.value = Alex.ended()
        assertEquals(Alex, source.first()?.owner)
        listOf(Alex.signedOut(), AuthState.Initializing, SessionOwner("other server", "alex").signedIn()).forEach {
            auth.authState.value = it
            assertNull(source.first())
        }
    }

    @Test
    fun `another address of the server keeps the owner`() = runTest {
        val session = session()
        servers.current.value = Server("https://photos.example/", id = "key/1")

        assertEquals(ContentSource(Alex, "https://photos.example/"), session.source.first())
    }

    @Test
    fun `every time the server is reached counts and a running check changes nothing`() = runTest {
        val session = session()
        val seen = mutableListOf<ServerContact>()
        backgroundScope.launch { session.contact.collect { seen += it } }
        val address = requireNotNull(ServerAddress.ofBaseUrl("http://192.168.1.20/"))
        fun connected() = ServerConnection.Connected(address, address.toServer("key/1"))

        listOf(connected(), ServerConnection.Checking, connected(), ServerConnection.Unreachable(offline = true, emptyList()), connected())
            .forEach {
                runCurrent()
                manager.connection.value = it
            }
        runCurrent()

        assertEquals(listOf(ServerContact(0), ServerContact(1), ServerContact(2), ServerContact(2, isLost = true), ServerContact(3)), seen)
    }

    private fun TestScope.connectedTimes(): () -> Int {
        val address = requireNotNull(ServerAddress.ofBaseUrl("http://192.168.1.20/"))
        manager.connection.value = ServerConnection.Connected(address, address.toServer("key/1"))
        var last = ServerContact()
        backgroundScope.launch { session().contact.collect { last = it } }
        runCurrent()
        return {
            runCurrent()
            last.times
        }
    }

    /** MOB-IMG-8: what the phone saved is in the grid without a pull, but a batch does not reload it for every image. */
    @Test
    fun `content is loaded again once a batch of uploads has arrived`() = runTest {
        val done = UploadState.Finished(Instant.fromEpochSeconds(0))
        uploads.hold(done)
        val times = connectedTimes()
        assertEquals(1, times())

        uploads.hold(done, UploadState.Uploading(1), UploadState.Waiting)
        assertEquals(1, times())
        uploads.hold(done, done, UploadState.Waiting)
        assertEquals(1, times())
        uploads.hold(done, done, UploadState.AlreadySaved("i"))
        assertEquals(2, times())

        uploads.hold(done)
        assertEquals(2, times(), "what leaves the list after a day is no news")
    }

    @Test
    fun `content is loaded again when the user returns to the app`() = runTest {
        val times = connectedTimes()

        foreground.isForeground.value = false
        assertEquals(1, times())
        foreground.isForeground.value = true

        assertEquals(2, times())
    }

    @Test
    fun `content is loaded again after a change of this phone`() = runTest {
        val times = connectedTimes()

        changes.onRemoved(listOf("a"))

        assertEquals(2, times())
    }

    /** MOB-CONN-8. */
    @Test
    fun `changing needs a server that is reached and a live session`() = runTest {
        val address = requireNotNull(ServerAddress.ofBaseUrl("http://192.168.1.20/"))
        val connected = ServerConnection.Connected(address, address.toServer("key/1"))
        var canEdit: Boolean? = null
        backgroundScope.launch { session().canEdit.collect { canEdit = it } }
        fun after(connection: ServerConnection): Boolean? {
            manager.connection.value = connection
            runCurrent()
            return canEdit
        }

        assertEquals(false, after(ServerConnection.Checking))
        assertEquals(true, after(connected))
        assertEquals(true, after(ServerConnection.Checking), "a running check greys nothing out")
        assertEquals(false, after(ServerConnection.Unreachable(offline = true, emptyList())))
        assertEquals(true, after(connected))
        auth.authState.value = Alex.ended()
        runCurrent()
        assertEquals(false, canEdit)
    }

    @Test
    fun `the server is looked for only while it is lost`() = runTest {
        val session = session()
        session.findServer()
        assertEquals(0, manager.tries)

        manager.connection.value = ServerConnection.Unreachable(offline = false, emptyList())
        session.findServer()
        assertEquals(1, manager.tries)
    }
}
