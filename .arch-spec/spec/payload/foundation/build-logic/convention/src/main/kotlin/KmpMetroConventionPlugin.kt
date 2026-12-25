import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * `{{CONVENTION_PREFIX}}.kmp.metro` — dependency injection. Apply in every module that declares `@Inject`,
 * `@Contributes…` or `@DependencyGraph` types: Metro is a Kotlin compiler plugin, so it generates factories and
 * contribution hints only while compiling a module it is applied to. A module that forgets it contributes nothing.
 *
 * The plugin adds its own runtime dependency. There is no annotation processor and no generated source.
 */
class KmpMetroConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        requireKmpLibrary("{{CONVENTION_PREFIX}}.kmp.metro")
        pluginManager.apply("dev.zacsweers.metro")
    }
}
