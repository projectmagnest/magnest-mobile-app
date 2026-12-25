import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.getByType

/**
 * `{{CONVENTION_PREFIX}}.android.application.compose` — Compose for `:androidApp`, on the same artifacts and versions as
 * the shared modules. Apply it **after** `{{CONVENTION_PREFIX}}.android.application`.
 */
class AndroidApplicationComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        check(pluginManager.hasPlugin("com.android.application")) {
            "$path: apply {{CONVENTION_PREFIX}}.android.application before its .compose convention (BUILD-05)."
        }
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        configureAndroidCompose(extensions.getByType<ApplicationExtension>())
    }
}
