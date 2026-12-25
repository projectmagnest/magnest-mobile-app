package io.projectmagnest.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import io.projectmagnest.auth.AuthState.Reason
import io.projectmagnest.auth.network.TokenRejection
import io.projectmagnest.auth.support.AuthTestEnv
import io.projectmagnest.auth.support.FakeServerProvider
import io.projectmagnest.auth.support.HOME
import io.projectmagnest.auth.support.InMemorySecureStore
import io.projectmagnest.auth.support.WORK
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AuthManagerTest {

    private val expired = TokenRejection(Reason.SESSION_EXPIRED)

    private fun TestScope.start(
        disk: InMemorySecureStore = InMemorySecureStore(),
        servers: FakeServerProvider = FakeServerProvider(),
        revoker: SessionRevoker? = null,
    ) = AuthTestEnv(backgroundScope, disk, servers, revoker).also { runCurrent() }

    // region launch

    @Test
    fun `without a stored token the app starts signed out`() = runTest {
        assertEquals(AuthState.Unauthenticated("home", Reason.NO_SESSION), start().auth.authState.value)
    }

    @Test
    fun `a stored token means signed in after a restart without asking the server`() = runTest {
        val first = start()
        first.auth.signIn(HOME, "t1", userId = "alice")

        val second = start(disk = first.disk)

        assertEquals(AuthState.Authenticated("home", "alice"), second.auth.authState.value)
        assertEquals("t1", second.auth.tokenFor(HOME))
    }

    @Test
    fun `damaged stored data is no session`() = runTest {
        val disk = InMemorySecureStore().apply { entries["session:home"] = "{broken" }

        assertEquals(AuthState.Unauthenticated("home", Reason.NO_SESSION), start(disk = disk).auth.authState.value)
    }

    @Test
    fun `a request at launch waits for the stored token instead of going out without one`() = runTest {
        val disk = start().also { it.auth.signIn(HOME, "t1") }.disk
        disk.gate = CompletableDeferred()
        val env = start(disk = disk)
        val token = async { env.auth.tokenFor(HOME) }
        runCurrent()
        assertFalse(token.isCompleted)
        assertEquals(AuthState.Initializing, env.auth.authState.value)

        disk.gate?.complete(Unit)

        assertEquals("t1", token.await())
    }

    // endregion

    // region servers

    @Test
    fun `each server has its own session and its token goes to no other`() = runTest {
        val env = start()
        env.auth.signIn(HOME, "home-token")
        env.auth.signIn(WORK, "work-token")
        assertEquals(AuthState.Authenticated("home", null), env.auth.authState.value)
        assertNull(env.auth.tokenFor(WORK), "work is not the current server")

        env.servers.current.value = WORK
        runCurrent()

        assertEquals(AuthState.Authenticated("work", null), env.auth.authState.value)
        assertEquals("work-token", env.auth.tokenFor(WORK))
        assertNull(env.auth.tokenFor(HOME))
    }

    @Test
    fun `without a server nobody is signed in`() = runTest {
        val env = start(servers = FakeServerProvider(null))

        assertEquals(AuthState.Unauthenticated(null, Reason.NO_SESSION), env.auth.authState.value)
        assertNull(env.auth.tokenFor(HOME))
    }

    @Test
    fun `forgetting another server keeps the current session`() = runTest {
        val env = start()
        env.auth.signIn(HOME, "t1")
        env.auth.signIn(WORK, "t2")

        env.auth.forget("work")

        assertEquals(setOf("session:home"), env.disk.entries.keys)
        assertIs<AuthState.Authenticated>(env.auth.authState.value)
    }

    // endregion

    // region a rejected token

    @Test
    fun `a rejected live token ends the session and a restart remembers how`() = runTest {
        val env = start()
        env.auth.signIn(HOME, "t1", userId = "alice")

        env.auth.onTokenRejected(HOME, "t1", TokenRejection(Reason.SESSION_REVOKED, SessionEndReason.NEW_LOGIN))

        val ended = AuthState.Unauthenticated("home", Reason.SESSION_REVOKED, SessionEndReason.NEW_LOGIN, "alice")
        assertEquals(ended, env.auth.authState.value)
        assertNull(env.auth.tokenFor(HOME))
        assertFalse(env.disk.entries.values.any { "t1" in it }, "the dead token is wiped")
        assertEquals(ended, start(disk = env.disk).auth.authState.value)
    }

    @Test
    fun `a late rejection of an old token does not end the newer session`() = runTest {
        val env = start()
        env.auth.signIn(HOME, "old")
        env.auth.signIn(HOME, "new")

        env.auth.onTokenRejected(HOME, "old", expired)

        assertIs<AuthState.Authenticated>(env.auth.authState.value)
        assertEquals("new", env.auth.tokenFor(HOME))
    }

    @Test
    fun `a late rejection by the previous server does not end the session on the current one`() = runTest {
        val env = start()
        env.auth.signIn(HOME, "same")
        env.auth.signIn(WORK, "same")
        env.servers.current.value = WORK
        runCurrent()

        env.auth.onTokenRejected(HOME, "same", expired)

        assertEquals(AuthState.Authenticated("work", null), env.auth.authState.value)
    }

    @Test
    fun `ten requests refused at once end the session once`() = runTest {
        val env = start()
        env.auth.signIn(HOME, "t1")
        val seen = mutableListOf<AuthState>()
        backgroundScope.launch { env.auth.authState.collect { seen += it } }
        runCurrent()

        repeat(10) { launch { env.auth.onTokenRejected(HOME, "t1", expired) } }
        runCurrent()

        assertEquals(1, seen.count { it is AuthState.Unauthenticated })
    }

    // endregion

    // region sign-out

    @Test
    fun `sign-out revokes with the token still attached then wipes it`() = runTest {
        var tokenAtRevoke: String? = null
        lateinit var env: AuthTestEnv
        env = start(revoker = {
            tokenAtRevoke = env.auth.tokenFor(HOME)
            true
        })
        env.auth.signIn(HOME, "t1")

        env.auth.signOut()

        assertEquals("t1", tokenAtRevoke)
        assertEquals(AuthState.Unauthenticated("home", Reason.SIGNED_OUT), env.auth.authState.value)
        assertTrue(env.disk.entries.isEmpty())
    }

    @Test
    fun `sign-out works offline - it retries gives up and wipes`() = runTest {
        var attempts = 0
        val env = start(revoker = {
            attempts++
            false
        })
        env.auth.signIn(HOME, "t1")

        env.auth.signOut()

        assertEquals(3, attempts)
        assertEquals(AuthState.Unauthenticated("home", Reason.SIGNED_OUT), env.auth.authState.value)
    }

    @Test
    fun `a revocation that hangs is given up`() = runTest {
        val env = start(revoker = { awaitCancellation() })
        env.auth.signIn(HOME, "t1")

        env.auth.signOut()

        assertEquals(AuthState.Unauthenticated("home", Reason.SIGNED_OUT), env.auth.authState.value)
    }

    @Test
    fun `a refusal of the token during sign-out is not reported as an expired session`() = runTest {
        lateinit var env: AuthTestEnv
        env = start(revoker = {
            env.auth.onTokenRejected(HOME, "t1", expired)
            true
        })
        env.auth.signIn(HOME, "t1")

        env.auth.signOut()

        assertEquals(AuthState.Unauthenticated("home", Reason.SIGNED_OUT), env.auth.authState.value)
    }

    @Test
    fun `a sign-in during the revocation survives the sign-out`() = runTest {
        lateinit var env: AuthTestEnv
        env = start(revoker = {
            env.auth.signIn(HOME, "t2")
            true
        })
        env.auth.signIn(HOME, "t1")

        env.auth.signOut()

        assertEquals("t2", env.auth.tokenFor(HOME))
    }

    // endregion
}
