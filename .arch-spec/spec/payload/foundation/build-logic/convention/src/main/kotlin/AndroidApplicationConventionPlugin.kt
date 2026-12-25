import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * `{{CONVENTION_PREFIX}}.android.application` — the `:androidApp` module: SDK levels, Java target, the version from
 * `version.properties` (BUILD-17..19), test defaults, lint defaults (BUILD-25), ktlint formatting (BUILD-26) and the
 * `checkModuleGraph` task (BUILD-24).
 */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        // AGP 9 has built-in Kotlin — never add `org.jetbrains.kotlin.android`.
        pluginManager.apply("com.android.application")

        val version = appVersion()
        // A pipeline that cannot push version bumps back passes -PversionCodeOverride=<int> (e.g. the commit count).
        val code = intProperty("versionCodeOverride") ?: version.code
        val label = version.label(isReleaseBuild())
        extensions.configure<ApplicationExtension> {
            configureKotlinAndroid(this)
            configureUnitTests(this)
            configureAndroidLint(lint, isHost = true)
            defaultConfig.targetSdk = ProjectConfig.TARGET_SDK
            defaultConfig.versionCode = code
            defaultConfig.versionName = label
        }
        configureModuleGraphCheck()
        configureSpotless()
    }
}
