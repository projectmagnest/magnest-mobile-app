import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * `{{CONVENTION_PREFIX}}.feature.ui` — a feature's UI module (`:x-ui`): library + Compose + Metro conventions and the
 * edges every feature UI needs: `:lib-ui` (theme, kit, BaseViewModel, which re-exports `:lib-common` and
 * `:feature-api`), navigation-compose for `XFeatureImpl`, `metroViewModel()`, and `:core-testing` for tests.
 *
 * The module's build file keeps only its namespace and its own edges (`:x-ui-api`, `:x`, infra it uses), so a
 * change to what every feature UI needs is made here once instead of in every scaffolded feature.
 * The kernel modules belong to the architecture component and are referenced only when a module applies this.
 */
class FeatureUiConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        with(pluginManager) {
            // Order matters: the other conventions configure the source sets the library convention creates.
            apply("{{CONVENTION_PREFIX}}.kmp.library")
            apply("{{CONVENTION_PREFIX}}.kmp.compose")
            apply("{{CONVENTION_PREFIX}}.kmp.metro")
        }

        extensions.configure<KotlinMultiplatformExtension> {
            sourceSets.getByName("commonMain").dependencies {
                implementation(project(":lib-ui"))
                implementation(libs.findLibrary("navigation-compose").get())
                implementation(libs.findLibrary("lifecycle-runtime-compose").get())
                implementation(libs.findLibrary("lifecycle-viewmodel-compose").get())
                implementation(libs.findLibrary("metrox-viewmodel-compose").get())
            }
            sourceSets.getByName("commonTest").dependencies {
                // Shared fakes for the kernel seams; test classpath only (MOD-07).
                implementation(project(":core-testing"))
            }
        }
    }
}
