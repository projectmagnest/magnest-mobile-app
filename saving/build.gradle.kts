// :saving — the feature's domain: images other apps share, copied into the app before anything else happens (MOB-IMG-1, 9), and where and
// how to save them (MOB-IMG-2, 3). Saving itself is the job of :upload-queue. No Compose, no ViewModels, so it is testable without UI.
plugins {
    alias(libs.plugins.projectmagnest.feature.domain)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "io.projectmagnest.saving.domain"
    }

    sourceSets {
        commonMain.dependencies {
            // api: what an image is, where its copy lies, and the quality to save it in are part of this module's public surface.
            api(project(":local-images"))
            api(project(":upload-queue"))
            api(project(":content")) // creating a collection
            implementation(project(":auth")) // whether there is anybody to save for
            implementation(project(":files")) // the folder outside of backups, and what is remembered
            implementation(project(":network"))
            implementation(project(":api-client"))
            implementation(project(":server")) // whether the server is reached
        }
        commonTest.dependencies {
            implementation(libs.ktor.client.mock)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
    }
}
