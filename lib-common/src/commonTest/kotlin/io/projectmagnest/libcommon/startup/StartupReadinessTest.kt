package io.projectmagnest.libcommon.startup

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StartupReadinessTest {

    private class PlainTask : StartupTask {
        override fun start() = Unit
    }

    private class SlowTask : StartupTask {
        val done = CompletableDeferred<Unit>()
        override fun start() = Unit
        override suspend fun awaitReady() = done.await()
    }

    @Test
    fun `without tasks that wait the app is ready at once`() = runTest {
        StartupReadiness(emptySet()).await()
        StartupReadiness(setOf(PlainTask())).await()
    }

    @Test
    fun `it is ready only when the slowest task is`() = runTest {
        val first = SlowTask()
        val second = SlowTask()
        var ready = false
        launch {
            StartupReadiness(setOf(first, PlainTask(), second)).await()
            ready = true
        }

        second.done.complete(Unit)
        runCurrent()
        assertFalse(ready)

        first.done.complete(Unit)
        runCurrent()
        assertTrue(ready)
    }
}
