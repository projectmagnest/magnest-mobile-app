import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * The targets of every shared module: Android, iPhone and iPad devices (`iosArm64`) and the simulator on Apple silicon
 * (`iosSimulatorArm64`). The default hierarchy adds `iosMain` / `iosTest` over the two iOS targets.
 *
 * The Android block of `com.android.kotlin.multiplatform.library` lives inside `kotlin { }`; there is no top-level
 * `android { }` extension in these modules.
 */
internal fun Project.configureKmpTargets() {
    extensions.configure<KotlinMultiplatformExtension> {
        targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
            compileSdk = ProjectConfig.COMPILE_SDK
            minSdk = ProjectConfig.MIN_SDK
            compilerOptions {
                jvmTarget.set(JvmTarget.fromTarget(ProjectConfig.JVM_TARGET.toString()))
            }
            configureAndroidLint(lint, isHost = false)
        }
        iosArm64()
        iosSimulatorArm64()
    }
}

/**
 * Test defaults for every shared module, so no module build file repeats them (BUILD-15).
 *
 * - Shared tests live in `commonTest` and run twice: on the JVM as Android host tests (`testAndroidHostTest`) and on
 *   the iOS simulator (`iosSimulatorArm64Test`, needs Xcode).
 * - `withHostTest`: this Android plugin has no JVM tests unless asked. Without the call `commonTest` still compiles
 *   for iOS, and the Android run silently does not exist.
 * - `isReturnDefaultValues = true`: Android code that logs calls `android.util.Log`; the stubbed android.jar would
 *   throw "Method … not mocked".
 * - The standard kit: kotlin-test, kotlinx-coroutines-test, Turbine. Hand-written fakes, no mocking library.
 */
internal fun Project.configureKmpTests() {
    extensions.configure<KotlinMultiplatformExtension> {
        targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
            withHostTest {
                isReturnDefaultValues = true
            }
        }
        sourceSets.getByName("commonTest").dependencies {
            implementation(libs.findLibrary("kotlin-test").get())
            implementation(libs.findLibrary("kotlinx-coroutines-test").get())
            implementation(libs.findLibrary("turbine").get())
        }
    }
}

/** Fails fast, with the fix in the message, when a convention is listed before the one it builds on (BUILD-05). */
internal fun Project.requireKmpLibrary(plugin: String) {
    check(pluginManager.hasPlugin("org.jetbrains.kotlin.multiplatform")) {
        "$path: apply {{CONVENTION_PREFIX}}.kmp.library before $plugin in the plugins block (BUILD-05)."
    }
}
