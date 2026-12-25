package io.projectmagnest.uploadqueue.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.time.Clock

@Qualifier
annotation class UploadScope

@BindingContainer
@ContributesTo(AppScope::class)
object UploadQueueBindings {

    @Provides
    @SingleIn(AppScope::class)
    @UploadScope
    fun provideUploadScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The time of day, for "saved at". Durations are measured with the kernel's `TimeSource`. */
    @Provides
    fun provideClock(): Clock = Clock.System
}
