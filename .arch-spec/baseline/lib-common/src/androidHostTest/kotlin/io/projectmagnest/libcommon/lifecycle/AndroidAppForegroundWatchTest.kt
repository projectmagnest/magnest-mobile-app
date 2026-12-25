package io.projectmagnest.libcommon.lifecycle

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AndroidAppForegroundWatchTest {

    private val owner = object : LifecycleOwner {
        override val lifecycle: Lifecycle get() = error("not used")
    }

    @Test
    fun `starts in the background and follows process start and stop`() {
        val watch = AndroidAppForegroundWatch()
        assertFalse(watch.isForeground.value)

        watch.onStart(owner)
        assertTrue(watch.isForeground.value)

        watch.onStop(owner)
        assertFalse(watch.isForeground.value)
    }
}
