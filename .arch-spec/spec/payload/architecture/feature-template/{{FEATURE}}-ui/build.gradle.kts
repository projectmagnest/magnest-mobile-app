// :{{FEATURE}}-ui — the feature's screens, ViewModels and its FeatureImpl (the nav-graph registration).
// The feature.ui convention brings library + Compose + Metro, :lib-ui, navigation-compose, metroViewModel()
// and :core-testing for tests; this file declares only the feature's own edges.
plugins {
    alias(libs.plugins.{{CONVENTION_PREFIX}}.feature.ui)
}

kotlin {
    android {
        namespace = "{{ROOT_PACKAGE}}.{{FEATURE_PKG}}.ui"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":{{FEATURE}}-ui-api"))
            implementation(project(":{{FEATURE}}"))
        }
    }
}
