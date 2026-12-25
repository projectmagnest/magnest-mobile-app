package io.projectmagnest.home.domain

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.MutableStateFlow
import io.projectmagnest.auth.AuthManager
import io.projectmagnest.auth.AuthState
import io.projectmagnest.network.server.Server
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import io.projectmagnest.coretesting.TestDispatcherProvider
import kotlin.coroutines.CoroutineContext

class DefaultHomeInteractorTest {

    /** Counts dispatches so the test can tell the interactor really switched to the injected dispatcher. */
    private class CountingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatches = 0
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatches++
            delegate.dispatch(context, block)
        }
    }

    @Test
    fun `the scaffolded summary loads as an empty success`() = runTest {
        val interactor = DefaultHomeInteractor(TestDispatcherProvider(StandardTestDispatcher(testScheduler)), auth)

        assertEquals(
            HomeResult.Success(HomeSummary(itemCount = 0)),
            interactor.loadSummary(),
        )
    }

    @Test
    fun `the work runs on the injected io dispatcher and not on the caller's`() = runTest {
        val io = CountingDispatcher(StandardTestDispatcher(testScheduler))
        val interactor = DefaultHomeInteractor(TestDispatcherProvider(io), auth)

        interactor.loadSummary()

        assertTrue(io.dispatches > 0, "main-safety: the interactor must move its own work off the caller")
    }

    @Test
    fun `signing out ends the session`() = runTest {
        DefaultHomeInteractor(TestDispatcherProvider(StandardTestDispatcher(testScheduler)), auth).signOut()

        assertEquals(1, auth.signOuts)
    }

    private val auth = object : AuthManager {
        var signOuts = 0
        override val authState = MutableStateFlow<AuthState>(AuthState.Initializing)
        override suspend fun signIn(server: Server, token: String, userId: String?, userName: String?) = Unit
        override suspend fun signOut() {
            signOuts++
        }
        override suspend fun forget(serverId: String) = Unit
    }
}
