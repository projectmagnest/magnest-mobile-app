// :connectivity — "can the app reach its server?": the platform's link state combined with a health probe of the current server on
// the module's own short-timeout HTTP engine. No UI, no Compose (KMP-03) and no session knowledge.
plugins {
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.library)
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.metro)
}

kotlin {
    android {
        namespace = "{{ROOT_PACKAGE}}.connectivity"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":lib-common"))
            implementation(project(":network")) // ServerProvider: which server to ask. Not its HTTP clients.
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
