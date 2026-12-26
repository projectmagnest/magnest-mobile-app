package io.projectmagnest.content.di

import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import io.projectmagnest.libcommon.paging.PagingConfig

/** For every grid of images. */
@Qualifier
annotation class ImagePaging

/** Work that outlives a screen. */
@Qualifier
annotation class ContentScope

@BindingContainer
@ContributesTo(AppScope::class)
object ContentBindings {

    @Provides
    @ContentScope
    @SingleIn(AppScope::class)
    fun provideContentScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** A phone shows six to eight images at once. The server gives at most 100. */
    @Provides
    @ImagePaging
    fun provideImagePaging(): PagingConfig = PagingConfig(pageSize = 50, prefetchDistance = 20, reloadPageSize = 100)
}
