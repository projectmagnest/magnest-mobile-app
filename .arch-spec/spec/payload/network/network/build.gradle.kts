// :network — the HTTP stack every feature's endpoints go through: the server address (a runtime value), the ApiClient, the
// one shared Json, the example envelope + error helpers, and debug-only HTTP logging.
// It knows nothing about sessions: optional modules plug credentials and response observers in through DI (ServerHeader and
// ApiObserver sets), so it builds and runs on its own. No Compose here (KMP-03).
plugins {
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.library)
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.metro)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "{{ROOT_PACKAGE}}.network"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":lib-common"))
            // api: requests, responses and Json appear in this module's public surface, so features compile against them.
            api(libs.ktor.client.core)
            api(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            // api: LogLevel is in the signature of ServerHttpClientFactory.create.
            api(libs.ktor.client.logging)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.androidx.core.ktx)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(project(":core-testing"))
            implementation(libs.ktor.client.mock)
        }
    }
}
