plugins {
    `kotlin-dsl`
}

group = "io.projectmagnest.buildlogic"

// Convention plugins compile against the AGP / Kotlin / Compose / Spotless Gradle plugin APIs. They are
// `compileOnly` because the plugins themselves are put on the classpath by the consuming (root) build,
// which declares them `apply false` with versions from the catalog.
dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.compose.multiplatform.gradlePlugin)
    compileOnly(libs.spotless.gradlePlugin)

    // The module-graph rules and the version arithmetic (ModuleGraphRules, AppVersion) are plain Kotlin and unit-tested here:
    // `./gradlew :build-logic:convention:test`.
    testImplementation(libs.junit)
}

// Each convention plugin under a stable id; modules apply them by catalog alias,
// e.g. `alias(libs.plugins.projectmagnest.kmp.library)`.
gradlePlugin {
    plugins {
        // The Android host.
        register("androidApplication") {
            id = "projectmagnest.android.application"
            implementationClass = "AndroidApplicationConventionPlugin"
        }
        register("androidApplicationCompose") {
            id = "projectmagnest.android.application.compose"
            implementationClass = "AndroidApplicationComposeConventionPlugin"
        }
        // Shared (Kotlin Multiplatform) modules.
        register("kmpLibrary") {
            id = "projectmagnest.kmp.library"
            implementationClass = "KmpLibraryConventionPlugin"
        }
        register("kmpCompose") {
            id = "projectmagnest.kmp.compose"
            implementationClass = "KmpComposeConventionPlugin"
        }
        register("kmpMetro") {
            id = "projectmagnest.kmp.metro"
            implementationClass = "KmpMetroConventionPlugin"
        }
        register("kmpOpenApi") {
            id = "projectmagnest.kmp.openapi"
            implementationClass = "KmpOpenApiConventionPlugin"
        }
        register("kmpShared") {
            id = "projectmagnest.kmp.shared"
            implementationClass = "KmpSharedConventionPlugin"
        }
        // Feature-trio conventions (BUILD-03): a feature module's build file is its plugin, namespace and own edges.
        register("featureApi") {
            id = "projectmagnest.feature.api"
            implementationClass = "FeatureApiConventionPlugin"
        }
        register("featureUi") {
            id = "projectmagnest.feature.ui"
            implementationClass = "FeatureUiConventionPlugin"
        }
        register("featureDomain") {
            id = "projectmagnest.feature.domain"
            implementationClass = "FeatureDomainConventionPlugin"
        }
    }
}
