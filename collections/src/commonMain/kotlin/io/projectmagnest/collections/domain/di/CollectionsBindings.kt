package io.projectmagnest.collections.domain.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import dev.zacsweers.metro.SingleIn
import io.projectmagnest.libcommon.paging.PagingConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Keeping the list goes on when its screen is closed. */
@Qualifier
annotation class CollectionsScope

@Qualifier
annotation class CollectionsPaging

@BindingContainer
@ContributesTo(AppScope::class)
object CollectionsBindings {

    @Provides
    @SingleIn(AppScope::class)
    @CollectionsScope
    fun provideCollectionsScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The most the server gives at once: one page is what stays on the phone. */
    @Provides
    @CollectionsPaging
    fun provideCollectionsPaging(): PagingConfig = PagingConfig(pageSize = 100, prefetchDistance = 20)
}
