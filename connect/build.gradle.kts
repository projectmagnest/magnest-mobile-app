// :connect — the feature's domain: interactors, models, data access. No Compose, no ViewModels, so it is
// testable without UI. Connecting to a server: checking the address, and the sign-in on the server's own page (OAuth code with PKCE).
plugins {
    alias(libs.plugins.projectmagnest.feature.domain)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "io.projectmagnest.connect.domain"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":server")) // checks the address and becomes the app's server
            implementation(project(":auth")) // keeps the token; SecureStore for the running sign-in
            implementation(project(":network"))
            implementation(project(":api-client"))
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
        commonTest.dependencies {
            implementation(libs.ktor.client.mock)
        }
    }
}
