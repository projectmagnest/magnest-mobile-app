package io.projectmagnest.settings.domain

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import io.projectmagnest.coretesting.TestDispatcherProvider
import kotlin.coroutines.CoroutineContext

class DefaultSettingsInteractorTest {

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
        val interactor = DefaultSettingsInteractor(TestDispatcherProvider(StandardTestDispatcher(testScheduler)))

        assertEquals(
            SettingsResult.Success(SettingsSummary(itemCount = 0)),
            interactor.loadSummary(),
        )
    }

    @Test
    fun `the work runs on the injected io dispatcher and not on the caller's`() = runTest {
        val io = CountingDispatcher(StandardTestDispatcher(testScheduler))
        val interactor = DefaultSettingsInteractor(TestDispatcherProvider(io))

        interactor.loadSummary()

        assertTrue(io.dispatches > 0, "main-safety: the interactor must move its own work off the caller")
    }
}
