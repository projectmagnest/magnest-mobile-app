// :files — addresses of files stored on the server. No UI, no HTTP: image loading and the image composables live in :images,
// so domain modules can resolve a file's URL without compiling Compose (IMG-01).
plugins {
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.library)
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.metro)
}

kotlin {
    android {
        namespace = "{{ROOT_PACKAGE}}.files"
    }

    sourceSets {
        commonMain.dependencies {
            // api: FilesConfig, which the host creates, names Server.
            api(project(":network"))
            implementation(project(":lib-common"))
        }
    }
}
