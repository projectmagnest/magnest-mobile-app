package io.projectmagnest.shared

import io.projectmagnest.item.domain.export.MediaStoreGallery
import io.projectmagnest.item.domain.export.SharedCopies
import io.projectmagnest.content.internal.DefaultStoredImages
import io.projectmagnest.item.ui.screen.ItemViewModel
import io.projectmagnest.uploadqueue.internal.UploadNotices
import io.projectmagnest.uploadqueue.internal.UploadEngine
import io.projectmagnest.uploadqueue.UploadSettings
import android.content.ContextWrapper
import android.content.Intent
import dev.zacsweers.metro.createGraphFactory
import io.projectmagnest.collections.domain.kept.CollectionsKeeper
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

    private val graph = createGraphFactory<AndroidAppGraph.Factory>().create(
        ContextWrapper(null),
        AppBuild(isDebug = false),
        UploadNotifications(icon = 0, openUploads = Intent()),
    )

    @Test
    fun `the start destination's ViewModel comes from the graph`() {
        assertContains(graph.assistedFactoryProviders.keys, LibraryViewModel::class)
    }

    @Test
    fun `the item view's ViewModel comes from the graph`() {
        assertContains(graph.assistedFactoryProviders.keys, ItemViewModel::class)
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
    fun `what is kept of another user's collections is deleted without a screen`() {
        assertEquals(1, graph.startupTasks.count { it is CollectionsKeeper })
    }

    @Test
    fun `the images of a sheet that was killed are deleted without a screen`() {
        assertEquals(1, graph.startupTasks.count { it is FileDrafts })
    }

    @Test
    fun `the upload queue starts with the app`() {
        assertEquals(1, graph.startupTasks.count { it is UploadEngine })
        assertEquals(1, graph.startupTasks.count { it is UploadNotices })
        assertEquals(1, graph.startupTasks.count { it is UploadSettings })
    }

    @Test
    fun `the files of another user are deleted without a screen`() {
        assertEquals(1, graph.startupTasks.count { it is DefaultStoredImages })
        assertEquals(1, graph.startupTasks.count { it is SharedCopies })
        assertEquals(1, graph.startupTasks.count { it is MediaStoreGallery })
    }
}
