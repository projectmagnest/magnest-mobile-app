// :saving — the feature's domain: images other apps share, copied into the app before anything else happens (MOB-IMG-1, 9).
// No Compose, no ViewModels, so it is testable without UI.
plugins {
    alias(libs.plugins.projectmagnest.feature.domain)
}

kotlin {
    android {
        namespace = "io.projectmagnest.saving.domain"
    }

    sourceSets {
        commonMain.dependencies {
            // api: what an image is, and where its copy lies, is part of this module's public surface.
            api(project(":local-images"))
            implementation(project(":auth")) // whether there is anybody to save for
            implementation(project(":files")) // the folder outside of backups
        }
    }
}
