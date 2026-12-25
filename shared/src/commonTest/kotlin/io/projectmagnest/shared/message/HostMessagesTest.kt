package io.projectmagnest.shared.message

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.network.server.Server
import io.projectmagnest.server.AddressAttempt
import io.projectmagnest.server.AddressFailure
import io.projectmagnest.server.ServerAddress
import io.projectmagnest.server.ServerConnection
import io.projectmagnest.server.ServerManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** MOB-CONN-8 and 9: which message the host shows, and when it goes away. */
@OptIn(ExperimentalCoroutinesApi::class)
class HostMessagesTest {

    private val home = requireNotNull(ServerAddress.ofBaseUrl("http://192.168.1.20:8080/"))
    private val servers = FakeServers()
    private val auth = FakeAuth()
    private val lost = ServerConnection.Unreachable(offline = false, listOf(AddressAttempt(home, AddressFailure.NoAnswer)))

    private fun connected() = ServerConnection.Connected(home, home.toServer("key"))
    private fun ended() = AuthState.Unauthenticated("key", AuthState.Reason.SESSION_REVOKED, userId = "alex")

    private fun TestScope.messages() = HostMessages(servers, auth, backgroundScope).also { runCurrent() }

    private fun TestScope.show(connection: ServerConnection) {
        servers.connection.value = connection
        runCurrent()
    }

    @Test
    fun `the first connection says nothing`() = runTest {
        val messages = messages()
        show(connected())

        assertNull(messages.current.value)
    }

    @Test
    fun `a lost server is reported until it answers and then the good news goes away by itself`() = runTest {
        val messages = messages()
        show(lost)
        assertEquals(HostMessage.ServerNotReached, messages.current.value)

        show(ServerConnection.Checking)
        assertEquals(HostMessage.ServerNotReached, messages.current.value, "no flicker while checking")

        show(connected())
        assertEquals(HostMessage.ConnectedAgain, messages.current.value)
        advanceTimeBy(HostMessages.CONNECTED_AGAIN_MILLIS + 1)
        assertNull(messages.current.value)

        show(connected())
        assertNull(messages.current.value)
    }

    @Test
    fun `the good news outlasts further proofs of a network that settles`() = runTest {
        val messages = messages()
        show(lost)
        show(connected())
        show(ServerConnection.Checking)
        show(connected())
        assertEquals(HostMessage.ConnectedAgain, messages.current.value)

        advanceTimeBy(HostMessages.CONNECTED_AGAIN_MILLIS + 1)
        assertNull(messages.current.value)
    }

    @Test
    fun `no network and a home network that is not allowed have messages of their own`() = runTest {
        val messages = messages()
        show(ServerConnection.Unreachable(offline = true, emptyList()))
        assertEquals(HostMessage.Offline, messages.current.value)

        show(ServerConnection.Unreachable(offline = false, listOf(AddressAttempt(home, AddressFailure.HomeNetworkNotAllowed))))
        assertEquals(HostMessage.HomeNetworkNeeded("192.168.1.20:8080"), messages.current.value)
    }

    @Test
    fun `an ended session asks to sign in for as long as it lasts but only when the server is there`() = runTest {
        val messages = messages()
        show(connected())
        auth.authState.value = ended()
        runCurrent()
        assertEquals(HostMessage.SignInAgain, messages.current.value)

        show(lost)
        assertEquals(HostMessage.ServerNotReached, messages.current.value)
        show(connected())
        assertEquals(HostMessage.SignInAgain, messages.current.value)

        auth.authState.value = AuthState.Authenticated("key", "alex")
        advanceTimeBy(HostMessages.CONNECTED_AGAIN_MILLIS + 1)
        assertNull(messages.current.value)
    }

    @Test
    fun `having no server says nothing`() = runTest {
        val messages = messages()
        auth.authState.value = AuthState.Unauthenticated("key", AuthState.Reason.SIGNED_OUT)
        show(lost)
        show(ServerConnection.NoServer)

        assertNull(messages.current.value)
    }

    private class FakeServers : ServerManager {
        override val connection = MutableStateFlow<ServerConnection>(ServerConnection.Starting)
        override val addresses = MutableStateFlow(emptyList<ServerAddress>())
        override suspend fun connect(address: ServerAddress, identityKey: String) = Unit
        override suspend fun forget() = Unit
        override fun tryAgain() = Unit
    }

    private class FakeAuth : AuthManager {
        override val authState = MutableStateFlow<AuthState>(AuthState.Authenticated("key", "alex"))
        override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) = Unit
        override suspend fun signOut() = Unit
        override suspend fun forget(serverId: String) = Unit
    }
}
