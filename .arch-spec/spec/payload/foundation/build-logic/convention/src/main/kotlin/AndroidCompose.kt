import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * Compose for the Android host. It uses the Compose Multiplatform coordinates, whose Android variants are the matching
 * AndroidX artifacts: one Compose version for the app and the shared modules, and no second one from a BOM.
 */
internal fun Project.configureAndroidCompose(extension: ApplicationExtension) {
    extension.buildFeatures.compose = true

    dependencies {
        add("implementation", libs.findLibrary("compose-runtime").get())
        add("implementation", libs.findLibrary("compose-foundation").get())
        add("implementation", libs.findLibrary("compose-ui").get())
        add("implementation", libs.findLibrary("compose-material3").get())
        add("implementation", libs.findLibrary("compose-ui-tooling-preview").get())
        add("debugImplementation", libs.findLibrary("compose-ui-tooling").get())
    }
}
