package io.projectmagnest.shared

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import io.projectmagnest.libcommon.build.AppBuild

/** The dependency graph of the iOS app: every contribution to `AppScope`, plus what only the app can supply. */
@DependencyGraph(AppScope::class)
internal interface IosAppGraph : SharedGraph {

    @DependencyGraph.Factory
    fun interface Factory {
        fun create(@Provides build: AppBuild): IosAppGraph
    }
}
