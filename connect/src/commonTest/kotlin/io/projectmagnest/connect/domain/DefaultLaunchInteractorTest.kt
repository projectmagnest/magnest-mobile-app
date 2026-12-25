package io.projectmagnest.connect.domain

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.auth.store.SecureStore
import io.projectmagnest.libcommon.startup.StartupReadiness
import io.projectmagnest.libcommon.startup.StartupTask
import io.projectmagnest.network.server.Server
import io.projectmagnest.network.server.ServerProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** MOB-CONN-12. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLaunchInteractorTest {

    private val servers = object : ServerProvider {
        override val current = MutableStateFlow<Server?>(Server("http://192.168.1.20:8080/", id = "key"))
        override suspend fun awaitLoaded() = Unit
    }

    private val auth = object : AuthManager {
        override val authState = MutableStateFlow<AuthState>(AuthState.Initializing)
        override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) = Unit
        override suspend fun signOut() = Unit
        override suspend fun forget(serverId: String) = Unit
    }

    private val disk = object : SecureStore {
        val entries = mutableMapOf<String, String>()
        override suspend fun read(key: String) = entries[key]
        override suspend fun write(key: String, value: String) {
            entries[key] = value
        }
        override suspend fun delete(key: String) {
            entries.remove(key)
        }
    }

    private val task = object : StartupTask {
        val isRead = CompletableDeferred<Unit>()
        override fun start() = Unit
        override suspend fun awaitReady() = isRead.await()
    }

    private val returns = SignInReturns()
    private val attempts = SignInAttemptStore(disk, Json)
    private val interactor = DefaultLaunchInteractor(servers, auth, returns, attempts, StartupReadiness(setOf(task)))

    private val signedIn = AuthState.Authenticated("key", "u1", "Alex")
    private val signedOut = AuthState.Unauthenticated("key", AuthState.Reason.NO_SESSION)
    private val ended = AuthState.Unauthenticated("key", AuthState.Reason.SESSION_REVOKED, userId = "u1")

    @Test
    fun `the host is named only where the app connects by itself`() = runTest {
        assertEquals(LaunchStatus.Unknown, interactor.status.first())
        auth.authState.value = signedIn
        assertEquals(LaunchStatus.Connecting("192.168.1.20"), interactor.status.first())

        auth.authState.value = signedOut
        assertEquals(LaunchStatus.GettingReady, interactor.status.first())
        servers.current.value = null
        assertEquals(LaunchStatus.GettingReady, interactor.status.first())
    }

    @Test
    fun `a signed-out user connects and everybody else sees the library`() = runTest {
        mapOf(
            signedIn to LaunchDestination.Content,
            ended to LaunchDestination.Content,
            signedOut to LaunchDestination.Connect,
        ).forEach { (session, destination) ->
            auth.authState.value = session
            assertEquals(destination, interactor.destination(), "$session")
        }
    }

    @Test
    fun `an answer from the browser is taken to the connect screen only when a sign-in is running`() = runTest {
        auth.authState.value = ended
        returns.receive("io.projectmagnest.android:/connected?code=c&state=s")
        assertEquals(LaunchDestination.Content, interactor.destination(), "sent by another app")

        attempts.write(SignInAttempt.create("http://192.168.1.20:8080/", "key"))
        assertEquals(LaunchDestination.Connect, interactor.destination())
        auth.authState.value = signedIn
        assertEquals(LaunchDestination.Content, interactor.destination())
    }

    @Test
    fun `ready means that the startup tasks are`() = runTest {
        val waiting = launch { interactor.awaitReady() }
        runCurrent()
        assertFalse(waiting.isCompleted)

        task.isRead.complete(Unit)
        runCurrent()
        assertTrue(waiting.isCompleted)
    }
}
