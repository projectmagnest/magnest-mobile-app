package io.projectmagnest.shared

import io.projectmagnest.featureapi.FeaturesHolder
import io.projectmagnest.libcommon.logging.Reporter
import io.projectmagnest.libcommon.startup.StartupTask
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SharedStartupTest {

    private class RecordingTask : StartupTask {
        val featuresSeen = mutableListOf<Int>()
        override fun start() {
            featuresSeen += FeaturesHolder.features().size
        }
    }

    @AfterTest
    fun tearDown() {
        FeaturesHolder.clear()
        Reporter.setLocalLogs(enabled = false)
    }

    @Test
    fun `every task starts once and finds the features registered`() {
        val tasks = List(2) { RecordingTask() }

        startShared(tasks.toSet(), isDebug = false)

        val registered = FeaturesHolder.features().size
        assertTrue(registered > 0, "the start destination's feature must be registered")
        tasks.forEach { assertEquals(listOf(registered), it.featuresSeen) }
    }

    @Test
    fun `a second start does not register the features twice`() {
        startShared(emptySet(), isDebug = false)
        val registered = FeaturesHolder.features().size

        startShared(emptySet(), isDebug = false)

        assertEquals(registered, FeaturesHolder.features().size)
    }
}
