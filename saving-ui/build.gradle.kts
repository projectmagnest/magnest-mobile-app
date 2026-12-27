// :saving-ui — the feature's screens and ViewModels: the sheet over the app that shares an image (MOB-IMG-1).
// The feature.ui convention brings library + Compose + Metro, :lib-ui, navigation-compose, metroViewModel()
// and :core-testing for tests; this file declares only the feature's own edges.
plugins {
    alias(libs.plugins.projectmagnest.feature.ui)
}

kotlin {
    android {
        namespace = "io.projectmagnest.saving.ui"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":saving-ui-api"))
            implementation(project(":saving"))
            implementation(project(":editing")) // choosing a collection
            implementation(project(":images")) // the pictures in the sheet
        }
    }
}
