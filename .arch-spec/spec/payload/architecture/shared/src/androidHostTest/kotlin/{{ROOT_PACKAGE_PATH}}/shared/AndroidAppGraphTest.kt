package {{ROOT_PACKAGE}}.shared

import android.content.ContextWrapper
import dev.zacsweers.metro.createGraphFactory
import {{ROOT_PACKAGE}}.home.ui.screen.HomeViewModel
import {{ROOT_PACKAGE}}.libcommon.build.AppBuild
import {{ROOT_PACKAGE}}.libcommon.lifecycle.AndroidAppForegroundWatch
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
        assertContains(graph.viewModelProviders.keys, HomeViewModel::class)
    }

    @Test
    fun `the foreground watch starts with the app`() {
        assertEquals(1, graph.startupTasks.count { it is AndroidAppForegroundWatch })
    }
}
