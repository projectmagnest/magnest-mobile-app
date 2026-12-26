// :images — the app's one Coil image loader over the credential-aware HTTP client, registered as Coil's singleton, plus the
// MagnestRemoteImage / MagnestAvatar composables. UI modules depend on this; domain modules on :files only.
plugins {
    alias(libs.plugins.projectmagnest.kmp.library)
    alias(libs.plugins.projectmagnest.kmp.compose)
    alias(libs.plugins.projectmagnest.kmp.metro)
}

kotlin {
    android {
        namespace = "io.projectmagnest.images"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":lib-ui"))
            implementation(project(":lib-common"))
            // KeptImages, which this module implements, and the folder of the disk cache.
            implementation(project(":files"))
            // api: the grid shows the images of the lists.
            api(project(":content"))
            // The client the loader fetches through.
            implementation(project(":network"))
            // api: feature code that calls AsyncImage directly gets the configured singleton.
            api(libs.coil.compose)
            implementation(libs.coil.network.ktor)
            implementation(libs.telephoto.zoomable)
        }
        androidMain.dependencies {
            implementation(libs.telephoto.sub.sampling)
            implementation(libs.coil.gif)
        }
    }
}
