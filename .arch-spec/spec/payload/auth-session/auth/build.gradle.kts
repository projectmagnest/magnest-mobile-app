// :auth — the session: one long-lived token per server, stored encrypted, attached to the current server's requests and ended
// when the backend says it is no longer valid. No UI and no Compose (KMP-03): the host decides what the user sees.
plugins {
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.library)
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.metro)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "{{ROOT_PACKAGE}}.auth"
        // The Keystore needs a device: `./gradlew :auth:connectedAndroidDeviceTest`, not part of the default gate (TEST-05).
        withDeviceTest {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    sourceSets {
        commonMain.dependencies {
            // api: Server appears in this module's public surface.
            api(project(":network"))
            implementation(project(":lib-common"))
        }
        androidMain.dependencies {
            implementation(libs.androidx.core.ktx)
        }
        commonTest.dependencies {
            implementation(project(":core-testing"))
            implementation(libs.ktor.client.mock)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(project(":core-testing"))
            implementation(libs.androidx.junit)
            implementation(libs.androidx.espresso.core) // brings the instrumentation runner
        }
    }
}
