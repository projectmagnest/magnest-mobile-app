package io.projectmagnest.shared

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import io.projectmagnest.files.FilesConfig

/** Where this app's files live (MOD-15): on the API's own host. The app shows only previews of images so far. */
@BindingContainer
@ContributesTo(AppScope::class)
internal object FilesBindings {
    @Provides
    fun provideFilesConfig(): FilesConfig = FilesConfig(filesPath = "api/v1/items/")
}
