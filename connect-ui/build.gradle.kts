// :connect-ui — the feature's screens, ViewModels and its FeatureImpl (the nav-graph registration).
// The feature.ui convention brings library + Compose + Metro, :lib-ui, navigation-compose, metroViewModel()
// and :core-testing for tests; this file declares only the feature's own edges.
plugins {
    alias(libs.plugins.projectmagnest.feature.ui)
}

kotlin {
    android {
        namespace = "io.projectmagnest.connect.ui"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":connect-ui-api"))
            implementation(project(":connect"))
        }
        androidMain.dependencies {
            implementation(libs.androidx.browser) // the sign-in page in a browser tab inside the app
        }
    }
}
