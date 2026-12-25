plugins {
    // The shared host: targets, Compose, Metro, the iOS framework and `generateIosVersionConfig` (BUILD-03, KMP-07).
    alias(libs.plugins.projectmagnest.kmp.shared)
}

kotlin {
    android {
        namespace = "io.projectmagnest.shared"
    }

    sourceSets {
        commonMain.dependencies {
            // Modules and features the shared host aggregates. The installer merges lines into this block; keep the
            // markers.
            // <arch-spec:shared-dependencies>
            implementation(project(":home-ui-api"))
            implementation(project(":home-ui"))
            implementation(project(":home"))
            implementation(project(":lib-common"))
            implementation(project(":lib-ui"))
            implementation(project(":feature-api"))
            implementation(libs.navigation.compose)
            implementation(libs.metrox.viewmodel.compose)
            implementation(project(":network")) // HTTP stack
            implementation(project(":auth")) // session: AuthManager, SessionShell for the session host extension
            implementation(project(":files")) // file addresses; the host provides FilesConfig (FilesBindings)
            implementation(project(":images")) // the Coil singleton loader over the credential-aware client
            implementation(project(":connectivity")) // changes of the network, for :server
            implementation(project(":server")) // the addresses and the proof of identity; ServerProvider and ServerGate of :network
            implementation(project(":connect-ui-api"))
            implementation(project(":connect-ui"))
            implementation(project(":connect"))
            // </arch-spec:shared-dependencies>
        }
    }
}
