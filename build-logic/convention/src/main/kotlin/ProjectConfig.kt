import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

/**
 * The SDK and bytecode levels every module shares. Change them here, never in a module build file.
 *
 * COMPILE_SDK may sit one above TARGET_SDK: some androidx releases require a newer compile SDK before an app
 * is ready to target it (see the toolchain notes in the catalog). The app always targets the latest Android; below 37 it may not ask
 * for the home network at all (PRJ-SRV-08).
 */
object ProjectConfig {
    const val COMPILE_SDK = 37
    const val MIN_SDK = 29
    const val TARGET_SDK = 37

    /**
     * Lowest iOS version the app installs on; written into the Xcode build settings by `generateIosVersionConfig`.
     * It may not go below what Compose Multiplatform supports (see the toolchain notes).
     */
    const val IOS_DEPLOYMENT_TARGET = "15.0"

    /** Java bytecode level; the conventions apply it to the Android app and to every shared module. */
    const val JVM_TARGET = 11
}

/**
 * The `libs` version catalog, for use inside convention plugins (`libs.findLibrary("…").get()`).
 *
 * MUST stay `internal`: a public `Project.libs` extension leaks onto the build-script classpath of every
 * module and shadows Gradle's generated type-safe `libs` accessor, breaking `libs.androidx.*` there.
 */
internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")
