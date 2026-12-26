package io.projectmagnest.shared

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import dev.zacsweers.metro.createGraphFactory
import io.projectmagnest.saving.ui.api.SavingRoutes
import io.projectmagnest.libcommon.build.AppBuild

/**
 * The shared app as the Android app sees it, and all of `:shared` that is public on Android. Creating it builds the
 * dependency graph and runs the shared startup, so create it exactly once, in `Application.onCreate`.
 */
public class SharedApp(context: Context, isDebug: Boolean, uploadNotifications: UploadNotifications) {

    private val graph = createGraphFactory<AndroidAppGraph.Factory>().create(
        context.applicationContext,
        AppBuild(isDebug),
        uploadNotifications,
    )

    init {
        startShared(graph.startupTasks, isDebug)
    }

    /** Registers the activity hooks of optional modules. Call in the activity's `onCreate`, before `setContent`. */
    public fun observeActivity(lifecycle: Lifecycle) {
        graph.hostActivityObservers.forEach(lifecycle::addObserver)
    }

    /** The browser came back from the server's sign-in page. [url] comes from outside and holds a one-time code: never log it. */
    public fun onSignInReturn(url: String): Unit = graph.signInReturns.receive(url)

    /** The next time the app shows one of its main parts, the upload queue opens on top of it. */
    public fun openUploads(): Unit = graph.entryRequests.open(SavingRoutes.QUEUE)

    /**
     * The whole UI, theme included. Each activity that shows it has its own back stack.
     *
     * @param startRoute where this entry point opens, a route without arguments. A second activity (one that receives
     *   shared content, say) passes its own route and so skips the launch screen.
     */
    @Composable
    public fun Content(startRoute: String = START_ROUTE) {
        AppRoot(graph, startRoute)
    }

    /**
     * The sheet for images another app shares, in a window that lies over that app.
     *
     * @param images their addresses. They come from outside and are checked before anything is read.
     * @param ownIntent the intent the window was opened with, if it came from this app itself: it names the collection the user adds to.
     * @param onSaved the sheet is gone and a short message is left at the bottom.
     */
    @Composable
    public fun ShareContent(
        images: List<String>,
        ownIntent: Intent?,
        onSaved: () -> Unit,
        onClose: () -> Unit,
        onConnect: () -> Unit,
        onSeeUploads: () -> Unit,
    ) {
        ShareRoot(graph, images, ownIntent?.saveInto(), onSaved, onClose, onConnect, onSeeUploads)
    }
}
