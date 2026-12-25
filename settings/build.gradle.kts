// :settings — the feature's domain: the server's addresses, signing out and changing the server (MOB-CONN-5, 10). No Compose, no ViewModels.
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
            implementation(project(":files"))
            implementation(project(":network"))
            implementation(project(":server"))
            implementation(project(":upload-queue")) // what would be lost by signing out
        }
    }
}
