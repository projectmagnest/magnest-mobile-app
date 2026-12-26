// :collections-ui — the feature's screens, ViewModels and its FeatureImpl (the nav-graph registration).
// The feature.ui convention brings library + Compose + Metro, :lib-ui, navigation-compose, metroViewModel()
// and :core-testing for tests; this file declares only the feature's own edges.
plugins {
    alias(libs.plugins.projectmagnest.feature.ui)
}

kotlin {
    android {
        namespace = "io.projectmagnest.collections.ui"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":collections-ui-api"))
            implementation(project(":collections"))
            implementation(project(":editing")) // names, conflicts, questions
            implementation(project(":images")) // the previews
        }
    }
}
