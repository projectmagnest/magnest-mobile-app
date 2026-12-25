package io.projectmagnest.library.domain.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import io.projectmagnest.libcommon.paging.PagingConfig

/** Keeping the library goes on when its screen is closed. */
@Qualifier
annotation class LibraryScope

@Qualifier
annotation class LibraryPaging

@BindingContainer
@ContributesTo(AppScope::class)
object LibraryBindings {

    @Provides
    @SingleIn(AppScope::class)
    @LibraryScope
    fun provideLibraryScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** A phone shows six to eight images at once. */
    @Provides
    @LibraryPaging
    fun provideLibraryPaging(): PagingConfig = PagingConfig(pageSize = 50, prefetchDistance = 20)
}
