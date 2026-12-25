// :server — the user's server: its addresses, which of them is in use, and the proof that the right server answers there. It is the
// `ServerProvider` and the `ServerGate` of :network. No UI and no Compose (KMP-03), so a share screen can use it too.
plugins {
    alias(libs.plugins.projectmagnest.kmp.library)
    alias(libs.plugins.projectmagnest.kmp.metro)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "io.projectmagnest.server"
        // The signature check on the oldest supported Android: `./gradlew :server:connectedAndroidDeviceTest` (TEST-05).
        withDeviceTest {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    sourceSets {
        commonMain.dependencies {
            // api: Server and AddressKind appear in this module's public surface.
            api(project(":network"))
            implementation(project(":lib-common"))
            implementation(project(":api-client"))
            implementation(project(":auth")) // SecureStore only: addresses and identity key are kept encrypted
            implementation(project(":connectivity")) // changes of the network
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
        androidMain.dependencies {
            implementation(libs.tink.android)
        }
        commonTest.dependencies {
            implementation(project(":core-testing"))
            implementation(libs.ktor.client.mock)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(kotlin("test"))
            implementation(libs.androidx.junit)
            implementation(libs.androidx.espresso.core) // brings the instrumentation runner
        }
    }
}
