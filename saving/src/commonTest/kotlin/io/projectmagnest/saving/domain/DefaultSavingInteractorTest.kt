package io.projectmagnest.saving.domain

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.network.server.Server
import io.projectmagnest.saving.domain.draft.DraftResult
import io.projectmagnest.saving.domain.draft.Drafts
import io.projectmagnest.saving.domain.draft.Refusal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

private class FakeAuth(state: AuthState) : AuthManager {
    override val authState = MutableStateFlow(state)
    override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) = Unit
    override suspend fun signOut() = Unit
    override suspend fun forget(serverId: String) = Unit
}

private object NoDrafts : Drafts {
    override fun new() = "d"
    override suspend fun copy(draft: String, index: Int, address: String) = DraftResult.Refused(Refusal.UNREADABLE)
    override fun discard(draft: String) = Unit
}

/** MOB-IMG-1: "If the app is not connected to a server yet, the sheet says so". */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSavingInteractorTest {

    private suspend fun isConnected(state: AuthState) = DefaultSavingInteractor(FakeAuth(state), NoDrafts).isConnected()

    @Test
    fun `without a server or a user there is nobody to save for`() = runTest {
        assertEquals(false, isConnected(AuthState.Unauthenticated(null, AuthState.Reason.NO_SESSION)))
        assertEquals(false, isConnected(AuthState.Unauthenticated("s", AuthState.Reason.NO_SESSION)))
        assertEquals(false, isConnected(AuthState.Unauthenticated("s", AuthState.Reason.SIGNED_OUT)))
    }

    @Test
    fun `a signed-in user and one whose session ended can save`() = runTest {
        assertEquals(true, isConnected(AuthState.Authenticated("s", "alex")))
        assertEquals(true, isConnected(AuthState.Unauthenticated("s", AuthState.Reason.SESSION_REVOKED, userId = "alex")))
    }

    @Test
    fun `it waits until the stored session is read`() = runTest {
        val auth = FakeAuth(AuthState.Initializing)
        val answer = async { DefaultSavingInteractor(auth, NoDrafts).isConnected() }
        runCurrent()
        assertFalse(answer.isCompleted)

        auth.authState.value = AuthState.Authenticated("s", "alex")

        assertEquals(true, answer.await())
    }
}
