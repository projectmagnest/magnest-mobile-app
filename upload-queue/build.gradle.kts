// :upload-queue — saved images on their way to the server. They wait here through a lost connection, a closed app and a restart
// (MOB-IMG-8, 10). No UI and no Compose (KMP-03), so a share screen can save without the app.
plugins {
    alias(libs.plugins.projectmagnest.kmp.library)
    alias(libs.plugins.projectmagnest.kmp.metro)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "io.projectmagnest.uploadqueue"
    }

    sourceSets {
        commonMain.dependencies {
            // api: whose image it is and what it is appear in this module's public surface.
            api(project(":auth"))
            api(project(":local-images"))
            implementation(project(":lib-common"))
            implementation(project(":files")) // the folder outside of backups
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(project(":core-testing"))
        }
    }
}
