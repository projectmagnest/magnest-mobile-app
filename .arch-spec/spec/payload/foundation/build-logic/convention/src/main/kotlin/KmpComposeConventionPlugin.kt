import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * `{{CONVENTION_PREFIX}}.kmp.compose` — Compose Multiplatform for a shared module: the compiler plugin, the common
 * Compose artifacts and the resources (`Res`) setup (BUILD-44).
 * Apply it **after** `{{CONVENTION_PREFIX}}.kmp.library` (it configures the source sets that one creates).
 */
class KmpComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        requireKmpLibrary("{{CONVENTION_PREFIX}}.kmp.compose")
        with(pluginManager) {
            apply("org.jetbrains.kotlin.plugin.compose")
            apply("org.jetbrains.compose")
        }
        configureComposeMultiplatform()
    }
}
