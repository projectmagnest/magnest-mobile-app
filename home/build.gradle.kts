// :home — the feature's domain: interactors, models, data access. No Compose, no ViewModels, so it is
// testable without UI. The feature.domain convention brings library + Metro, :lib-common and :core-testing for tests;
// add infra modules this feature uses (e.g. :network) in a `sourceSets { commonMain.dependencies { } }` block.
plugins {
    alias(libs.plugins.projectmagnest.feature.domain)
}

kotlin {
    android {
        namespace = "io.projectmagnest.home.domain"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":auth")) // sign out
        }
    }
}
