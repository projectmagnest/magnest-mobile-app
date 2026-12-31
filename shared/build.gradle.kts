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
            implementation(project(":lib-common"))
            implementation(project(":lib-ui"))
            implementation(project(":feature-api"))
            implementation(libs.navigation.compose)
            implementation(libs.metrox.viewmodel.compose)
            implementation(project(":network")) // HTTP stack
            implementation(project(":auth")) // session: AuthManager, SessionShell for the session host extension
            implementation(project(":files")) // file addresses; the host provides FilesConfig (FilesBindings)
            implementation(project(":local-images")) // images on the phone that are not saved yet
            implementation(project(":upload-queue")) // saved images on their way to the server
            implementation(project(":content")) // the lists of the user's images on the server
            implementation(project(":editing")) // how a change went, on every screen
            implementation(project(":images")) // the Coil singleton loader over the credential-aware client
            implementation(project(":connectivity")) // changes of the network, for :server
            implementation(project(":server")) // the addresses and the proof of identity; ServerProvider and ServerGate of :network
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
            implementation(project(":collections-ui-api")) // a main part of the app
            implementation(project(":collections-ui")) // registered as a feature
            implementation(project(":collections")) // contributes to the graph
            implementation(project(":item-ui-api")) // grids and the upload queue lead there
            implementation(project(":item-ui")) // registered as a feature
            implementation(project(":item")) // contributes to the graph
            implementation(project(":trash-ui-api")) // the library leads there
            implementation(project(":trash-ui")) // registered as a feature
            implementation(project(":trash")) // contributes to the graph
            implementation(project(":home-ui-api")) // a main part of the app
            implementation(project(":home-ui")) // registered as a feature
            // </arch-spec:shared-dependencies>
        }
    }
}
