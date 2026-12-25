// :images — the app's one Coil image loader over the credential-aware HTTP client, registered as Coil's singleton, plus the
// {{THEME_PREFIX}}RemoteImage / {{THEME_PREFIX}}Avatar composables. UI modules depend on this; domain modules on :files only.
plugins {
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.library)
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.compose)
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.metro)
}

kotlin {
    android {
        namespace = "{{ROOT_PACKAGE}}.images"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":lib-ui"))
            implementation(project(":lib-common"))
            // The client the loader fetches through.
            implementation(project(":network"))
            // api: feature code that calls AsyncImage directly gets the configured singleton.
            api(libs.coil.compose)
            implementation(libs.coil.network.ktor)
        }
    }
}
