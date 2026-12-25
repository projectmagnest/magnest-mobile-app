// :files — addresses of files stored on the server, and the small files the app keeps outside of backups. No UI, no HTTP: image loading
// and the image composables live in :images, so domain modules can resolve a file's URL without compiling Compose (IMG-01).
plugins {
    alias(libs.plugins.projectmagnest.kmp.library)
    alias(libs.plugins.projectmagnest.kmp.metro)
}

kotlin {
    android {
        namespace = "io.projectmagnest.files"
    }

    sourceSets {
        commonMain.dependencies {
            // api: FilesConfig, which the host creates, names Server.
            api(project(":network"))
            implementation(project(":lib-common"))
        }
        commonTest.dependencies {
            implementation(project(":core-testing"))
        }
    }
}
