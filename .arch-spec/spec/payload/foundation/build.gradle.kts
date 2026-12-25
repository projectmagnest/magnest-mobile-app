// Top-level build file. Declaring the plugins here (`apply false`) puts them on the shared build-script
// classpath, so the build-logic convention plugins can apply them by id on each module, and every module
// that applies one by alias resolves the same version.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.android.lint) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.metro) apply false
    alias(libs.plugins.spotless) apply false
}
