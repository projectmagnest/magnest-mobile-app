package io.projectmagnest.auth.session

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import io.projectmagnest.auth.AuthState.Reason
import io.projectmagnest.auth.SessionEndReason
import io.projectmagnest.auth.network.TokenRejection
import io.projectmagnest.auth.support.AuthTestEnv
import io.projectmagnest.auth.support.HOME
import io.projectmagnest.auth.support.WORK
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class SessionShellTest {

    private suspend fun TestScope.signedIn(): Pair<AuthTestEnv, SessionShell> {
        val env = AuthTestEnv(backgroundScope)
        val shell = SessionShell(env.auth, backgroundScope).also { it.start() }
        env.auth.signIn(HOME, "t1")
        runCurrent()
        return env to shell
    }

    private suspend fun TestScope.endSession(env: AuthTestEnv) {
        env.auth.onTokenRejected(HOME, "t1", TokenRejection(Reason.SESSION_REVOKED, SessionEndReason.NEW_LOGIN))
        runCurrent()
    }

    @Test
    fun `a live session that dies raises its notice and the next session clears it`() = runTest {
        val (env, shell) = signedIn()
        assertNull(shell.notice.value)

        endSession(env)
        assertEquals(SessionNotice.SignedInElsewhere, shell.notice.value)

        env.auth.signIn(HOME, "t2")
        runCurrent()
        assertNull(shell.notice.value)
    }

    @Test
    fun `dismissing clears the notice`() = runTest {
        val (env, shell) = signedIn()
        endSession(env)

        shell.dismissNotice()

        assertNull(shell.notice.value)
    }

    @Test
    fun `an explicit sign-out is silent`() = runTest {
        val (env, shell) = signedIn()

        env.auth.signOut()
        runCurrent()

        assertNull(shell.notice.value)
    }

    @Test
    fun `the notice of one server does not follow to the next`() = runTest {
        val (env, shell) = signedIn()
        endSession(env)

        env.servers.current.value = WORK
        runCurrent()

        assertNull(shell.notice.value)
    }
}
