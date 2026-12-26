package io.projectmagnest.content.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import io.projectmagnest.libcommon.paging.PagingConfig

/** For every grid of images. */
@Qualifier
annotation class ImagePaging

@BindingContainer
@ContributesTo(AppScope::class)
object ContentBindings {

    /** A phone shows six to eight images at once. */
    @Provides
    @ImagePaging
    fun provideImagePaging(): PagingConfig = PagingConfig(pageSize = 50, prefetchDistance = 20)
}
