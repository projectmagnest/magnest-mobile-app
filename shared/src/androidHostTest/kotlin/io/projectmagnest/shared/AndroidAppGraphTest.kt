package io.projectmagnest.shared

import android.content.ContextWrapper
import dev.zacsweers.metro.createGraphFactory
import io.projectmagnest.libcommon.build.AppBuild
import io.projectmagnest.libcommon.lifecycle.AndroidAppForegroundWatch
import io.projectmagnest.library.domain.kept.LibraryKeeper
import io.projectmagnest.library.ui.screen.LibraryViewModel
import io.projectmagnest.saving.domain.draft.FileDrafts
import io.projectmagnest.server.ServerManager
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/**
 * The graph itself is checked by the compiler. What it cannot see is a module that contributes to a set or a map and is
 * missing from `:shared`'s own dependencies: the entry is simply absent. This test pins the ones the app relies on.
 */
class AndroidAppGraphTest {

    private val graph = createGraphFactory<AndroidAppGraph.Factory>().create(ContextWrapper(null), AppBuild(isDebug = false))

    @Test
    fun `the start destination's ViewModel comes from the graph`() {
        assertContains(graph.viewModelProviders.keys, LibraryViewModel::class)
    }

    @Test
    fun `the foreground watch starts with the app`() {
        assertEquals(1, graph.startupTasks.count { it is AndroidAppForegroundWatch })
    }

    @Test
    fun `the search for the server's address starts with the app`() {
        assertEquals(1, graph.startupTasks.count { it is ServerManager })
    }

    @Test
    fun `what is kept of another user's library is deleted without a screen`() {
        assertEquals(1, graph.startupTasks.count { it is LibraryKeeper })
    }

    @Test
    fun `the images of a sheet that was killed are deleted without a screen`() {
        assertEquals(1, graph.startupTasks.count { it is FileDrafts })
    }
}
