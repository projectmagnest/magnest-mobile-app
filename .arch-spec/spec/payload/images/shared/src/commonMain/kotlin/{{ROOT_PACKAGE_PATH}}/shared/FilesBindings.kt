package {{ROOT_PACKAGE}}.shared

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import {{ROOT_PACKAGE}}.files.FilesConfig

/** Where this app's files live (MOD-15): on the API's own host, under the example contract's path. */
@BindingContainer
@ContributesTo(AppScope::class)
internal object FilesBindings {
    @Provides
    fun provideFilesConfig(): FilesConfig = FilesConfig()
}
