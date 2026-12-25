import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Project
import org.gradle.api.plugins.ExtensionAware
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.compose.ComposeExtension
import org.jetbrains.compose.resources.ResourcesExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * Wires the common Compose artifacts and Compose resources. The plugins are applied by the calling convention.
 *
 * Catalog entries are looked up by name (`findLibrary`) because the type-safe accessors are not generated for code
 * inside build-logic. The `compose.*` shortcuts of the Compose plugin are not used: they hide a version the catalog
 * should own (BUILD-10).
 */
internal fun Project.configureComposeMultiplatform() {
    extensions.configure<KotlinMultiplatformExtension> {
        targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
            // Compose resources travel to the APK as Android assets, and this Android plugin packages none by default.
            // Without the flag everything compiles and the first `stringResource` call crashes on a device.
            androidResources.enable = true
        }
        sourceSets.getByName("commonMain").dependencies {
            implementation(libs.findLibrary("compose-runtime").get())
            implementation(libs.findLibrary("compose-foundation").get())
            implementation(libs.findLibrary("compose-ui").get())
            implementation(libs.findLibrary("compose-material3").get())
            implementation(libs.findLibrary("compose-components-resources").get())
            implementation(libs.findLibrary("compose-ui-tooling-preview").get())
        }
    }
    dependencies {
        // Renders @Preview in the IDE. On this module's own runtime classpath only, so no app ever ships it.
        add("androidRuntimeClasspath", libs.findLibrary("compose-ui-tooling").get())
    }

    val compose = extensions.getByType<ComposeExtension>() as ExtensionAware
    compose.extensions.configure<ResourcesExtension> {
        // Stable and independent of the project name (the default package starts with it): `:orders-ui` reads
        // `io.projectmagnest.ordersui.resources.Res`. `Res` stays internal unless the module says otherwise (BUILD-44).
        packageOfResClass = "io.projectmagnest.${name.replace("-", "").lowercase()}.resources"
    }
}
