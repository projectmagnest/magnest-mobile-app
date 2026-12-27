// :library-ui — the feature's screens, ViewModels and its FeatureImpl (the nav-graph registration).
// The feature.ui convention brings library + Compose + Metro, :lib-ui, navigation-compose, metroViewModel()
// and :core-testing for tests; this file declares only the feature's own edges.
plugins {
    alias(libs.plugins.projectmagnest.feature.ui)
}

kotlin {
    android {
        namespace = "io.projectmagnest.library.ui"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":library-ui-api"))
            implementation(project(":library"))
            implementation(project(":editing")) // selecting images
            implementation(project(":images")) // the previews
        }
    }
}
