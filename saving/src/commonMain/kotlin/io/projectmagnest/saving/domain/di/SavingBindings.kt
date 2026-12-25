package io.projectmagnest.saving.domain.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import io.projectmagnest.saving.domain.draft.DraftLimits

/** Work that outlives the sheet, such as deleting its images. */
@Qualifier
annotation class SavingScope

@BindingContainer
@ContributesTo(AppScope::class)
object SavingBindings {

    @Provides
    @SingleIn(AppScope::class)
    @SavingScope
    fun provideSavingScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    fun provideDraftLimits(): DraftLimits = DraftLimits()
}
