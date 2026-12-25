package io.projectmagnest.shared

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Multibinds
import dev.zacsweers.metro.Provides
import io.projectmagnest.libcommon.build.AppBuild
import io.projectmagnest.libui.host.HostActivityObserver

/** The dependency graph of the Android app: every contribution to `AppScope`, plus what only the app can supply. */
@DependencyGraph(AppScope::class)
internal interface AndroidAppGraph : SharedGraph {

    /** The application context, for every binding that needs one. Read here too, so it counts as used from the start. */
    val applicationContext: Context

    /** Activity-lifecycle hooks contributed by optional modules; may be empty. See [HostActivityObserver]. */
    @Multibinds(allowEmpty = true)
    val hostActivityObservers: Set<HostActivityObserver>

    @DependencyGraph.Factory
    fun interface Factory {
        /** @param context the **application** context; it lives as long as the graph. */
        fun create(
            @Provides context: Context,
            @Provides build: AppBuild,
            @Provides notifications: UploadNotifications,
        ): AndroidAppGraph
    }
}
