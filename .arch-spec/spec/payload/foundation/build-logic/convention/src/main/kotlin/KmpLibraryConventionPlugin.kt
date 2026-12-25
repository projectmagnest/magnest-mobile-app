import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * `{{CONVENTION_PREFIX}}.kmp.library` — every shared module: Kotlin Multiplatform with an Android target and the two
 * iOS targets, SDK and Java levels, test defaults (BUILD-15), Android Lint on its Android code (BUILD-25), ktlint
 * formatting (BUILD-26) and the `checkModuleGraph` task (BUILD-24).
 *
 * The Android target comes from `com.android.kotlin.multiplatform.library`: one variant, so no build types, no flavors
 * and no `BuildConfig` in a shared module. A value that differs per build is injected by the host (BUILD-23).
 */
class KmpLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        with(pluginManager) {
            apply("org.jetbrains.kotlin.multiplatform")
            apply("com.android.kotlin.multiplatform.library")
            // Without this plugin a shared module has lint tasks for its host tests only: `androidMain` is never
            // analysed and `:androidApp:lintDebug` stays green over real findings (BUILD-48).
            apply("com.android.lint")
        }
        configureKmpTargets()
        configureKmpTests()
        configureModuleGraphCheck()
        configureSpotless()
    }
}
