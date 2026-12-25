package io.projectmagnest.coretesting

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import io.projectmagnest.libcommon.logging.Reporter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CoreTestingTest {

    @Test
    fun `the fake clock only moves when told to`() {
        val clock = FakeTimeSource(nowMillis = 100)
        clock.advanceBy(50)
        assertEquals(150, clock.elapsedRealtimeMillis())
    }

    @Test
    fun `the fake clock refuses to go back`() {
        assertFailsWith<IllegalArgumentException> { FakeTimeSource().advanceBy(-1) }
    }

    @Test
    fun `reports are captured inside the block and not after it`() {
        val reporter = recordReports { reporter ->
            Reporter.debug("hello", where = "CoreTestingTest")
            reporter
        }
        Reporter.debug("too late", where = "CoreTestingTest")

        assertEquals(listOf("[D][CoreTestingTest] hello"), reporter.lines)
    }

    @Test
    fun `main is replaced so work launched on it runs at once`() = runMainTest {
        var ran = false
        launch(Dispatchers.Main) { ran = true }
        assertTrue(ran)
    }

    @Test
    fun `a standard dispatcher shares its clock with main`() = runMainTest(StandardTestDispatcher()) {
        var ran = false
        launch(Dispatchers.Main) {
            delay(1_000)
            ran = true
        }
        assertFalse(ran)

        advanceUntilIdle()

        assertTrue(ran)
        assertEquals(1_000, currentTime)
    }

    @Test
    fun `io work runs on the test scheduler`() = runTest {
        val dispatchers = TestDispatcherProvider(StandardTestDispatcher(testScheduler))
        val result = withContext(dispatchers.io) { 42 }
        assertEquals(42, result)
    }
}
