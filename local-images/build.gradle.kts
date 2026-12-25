// :local-images — images that lie on the phone and are not saved yet: what they really are, how large, and how to crop them. No UI and
// no Compose (KMP-03): the upload queue and a share screen use it without the app.
plugins {
    alias(libs.plugins.projectmagnest.kmp.library)
    alias(libs.plugins.projectmagnest.kmp.metro)
}

kotlin {
    android {
        namespace = "io.projectmagnest.localimages"
    }

    sourceSets {
        commonMain.dependencies {
            // api: Path names the files in this module's public surface.
            api(libs.kotlinx.io.core)
            implementation(project(":lib-common"))
        }
        androidMain.dependencies {
            implementation(libs.androidx.exifinterface)
        }
        commonTest.dependencies {
            implementation(project(":core-testing"))
        }
    }
}
