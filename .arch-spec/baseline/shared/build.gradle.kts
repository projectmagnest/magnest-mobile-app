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
            implementation(project(":network")) // HTTP stack; the host decides the server (ServerBindings)
            implementation(project(":auth")) // session: AuthManager, SessionShell for the session host extension
            implementation(project(":files")) // file addresses; the host provides FilesConfig (FilesBindings)
            implementation(project(":images")) // the Coil singleton loader over the credential-aware client
            implementation(project(":connectivity")) // NetworkStateWatch; the banner layer of the host
            implementation(project(":connect-ui-api"))
            implementation(project(":connect-ui"))
            implementation(project(":connect"))
            implementation(project(":library-ui-api"))
            implementation(project(":library-ui"))
            implementation(project(":library"))
            implementation(project(":settings-ui-api"))
            implementation(project(":settings-ui"))
            implementation(project(":settings"))
            implementation(project(":saving-ui-api"))
            implementation(project(":saving-ui"))
            implementation(project(":saving"))
            implementation(project(":collections-ui-api"))
            implementation(project(":collections-ui"))
            implementation(project(":collections"))
            implementation(project(":item-ui-api"))
            implementation(project(":item-ui"))
            implementation(project(":item"))
            implementation(project(":trash-ui-api"))
            implementation(project(":trash-ui"))
            implementation(project(":trash"))
            // </arch-spec:shared-dependencies>
        }
    }
}
