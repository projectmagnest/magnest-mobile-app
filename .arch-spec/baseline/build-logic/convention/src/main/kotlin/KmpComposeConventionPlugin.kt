import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * `projectmagnest.kmp.compose` — Compose Multiplatform for a shared module: the compiler plugin, the common
 * Compose artifacts and the resources (`Res`) setup (BUILD-44).
 * Apply it **after** `projectmagnest.kmp.library` (it configures the source sets that one creates).
 */
class KmpComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        requireKmpLibrary("projectmagnest.kmp.compose")
        with(pluginManager) {
            apply("org.jetbrains.kotlin.plugin.compose")
            apply("org.jetbrains.compose")
        }
        configureComposeMultiplatform()
    }
}
