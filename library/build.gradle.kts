// :library — the feature's domain: the user's images as the server lists them, and the newest ones kept on the phone (MOB-LIB-2, 13).
// No Compose, no ViewModels, so it is testable without UI.
plugins {
    alias(libs.plugins.projectmagnest.feature.domain)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "io.projectmagnest.library.domain"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":network"))
            implementation(project(":api-client"))
            implementation(project(":auth")) // whose library it is
            implementation(project(":server")) // whether the server is reached, and since when
            implementation(project(":upload-queue")) // what this phone saved belongs into the grid
            implementation(project(":files")) // preview addresses; what is kept on the phone
        }
        commonTest.dependencies {
            implementation(libs.ktor.client.mock)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
    }
}
