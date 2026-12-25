package io.projectmagnest.images

import coil3.PlatformContext
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides

/** On Android Coil's context **is** the `Context` the graph already has; iOS has none, so Coil's stand-in is bound here. */
@BindingContainer
@ContributesTo(AppScope::class)
object IosImageBindings {
    @Provides
    fun providePlatformContext(): PlatformContext = PlatformContext.INSTANCE
}
