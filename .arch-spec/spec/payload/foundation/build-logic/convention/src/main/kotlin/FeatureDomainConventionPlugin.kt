import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * `{{CONVENTION_PREFIX}}.feature.domain` — a feature's domain module (`:x`): library + Metro conventions, `:lib-common`
 * (Reporter, dispatcher and clock seams), and `:core-testing` for tests. Deliberately no Compose: the domain stays
 * testable without UI (MOD-10).
 *
 * The module's build file adds only infra it uses (e.g. `:network`). The kernel modules belong to the
 * architecture component and are referenced only when a module applies this plugin.
 */
class FeatureDomainConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        with(pluginManager) {
            apply("{{CONVENTION_PREFIX}}.kmp.library")
            apply("{{CONVENTION_PREFIX}}.kmp.metro")
        }

        extensions.configure<KotlinMultiplatformExtension> {
            sourceSets.getByName("commonMain").dependencies {
                implementation(project(":lib-common"))
            }
            sourceSets.getByName("commonTest").dependencies {
                // Shared fakes for the kernel seams; test classpath only (MOD-07).
                implementation(project(":core-testing"))
            }
        }
    }
}
