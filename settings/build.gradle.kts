// :settings — the feature's domain: who is signed in where, and signing out (MOB-CONN-10). No Compose, no ViewModels.
plugins {
    alias(libs.plugins.projectmagnest.feature.domain)
}

kotlin {
    android {
        namespace = "io.projectmagnest.settings.domain"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":auth"))
            implementation(project(":network"))
        }
    }
}
