import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

/**
 * `{{CONVENTION_PREFIX}}.kmp.shared` — the `:shared` module only: the shared host (wiring, navigation, host chrome) and
 * the one framework the iOS app links (KMP-07).
 *
 * - One **static** framework: a second Kotlin framework in the same app would carry its own copy of the runtime and of
 *   every shared class, and a static one adds no dynamic library to load at launch.
 * - `explicitApi()`: whatever is public here becomes Swift API, so the compiler demands a written `public`.
 * - No `export(…)`: module types reach Swift only when a public declaration of `:shared` mentions them.
 */
class KmpSharedConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        with(pluginManager) {
            apply("{{CONVENTION_PREFIX}}.kmp.library")
            apply("{{CONVENTION_PREFIX}}.kmp.compose")
            apply("{{CONVENTION_PREFIX}}.kmp.metro")
        }
        extensions.configure<KotlinMultiplatformExtension> {
            explicitApi()
            targets.withType<KotlinNativeTarget>().configureEach {
                binaries.framework {
                    baseName = "Shared"
                    isStatic = true
                }
            }
        }
        registerIosVersionConfig()
    }
}
