// :item-ui — the feature's screens, ViewModels and its FeatureImpl (the nav-graph registration).
// The feature.ui convention brings library + Compose + Metro, :lib-ui, navigation-compose, metroViewModel()
// and :core-testing for tests; this file declares only the feature's own edges.
plugins {
    alias(libs.plugins.projectmagnest.feature.ui)
}

kotlin {
    android {
        namespace = "io.projectmagnest.item.ui"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":item-ui-api"))
            implementation(project(":item"))
            implementation(project(":editing")) // choosing collections, conflicts, questions
            implementation(project(":images")) // the image, full screen
        }
        androidMain.dependencies {
            implementation(libs.androidx.core.ktx) // hides the status bar
        }
    }
}
