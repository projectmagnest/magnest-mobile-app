// :content — the user's images as the server lists them: the library, Unsorted and collections, whose they are, and when they are worth
// loading again. Every feature that shows them uses it. No UI and no Compose (KMP-03).
plugins {
    alias(libs.plugins.projectmagnest.kmp.library)
    alias(libs.plugins.projectmagnest.kmp.metro)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "io.projectmagnest.content"
    }

    sourceSets {
        commonMain.dependencies {
            // api: the owner, the paging types and the file addresses appear in this module's public surface.
            api(project(":auth"))
            api(project(":lib-common"))
            api(project(":files"))
            api(libs.kotlinx.serialization.json) // the caller describes what it keeps
            api(libs.kotlinx.io.core) // where a stored image lies
            implementation(project(":network"))
            implementation(project(":api-client"))
            implementation(project(":server")) // whether the server is reached, and since when
            implementation(project(":upload-queue")) // what this phone saved belongs into the grids
        }
        commonTest.dependencies {
            implementation(project(":core-testing"))
            implementation(libs.ktor.client.mock)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
    }
}
