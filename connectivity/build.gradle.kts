// :connectivity — tells when the phone's network changes: another Wi-Fi, mobile data, a VPN coming or going. Whether the server can be
// reached is the question of :server. No UI and no Compose (KMP-03).
plugins {
    alias(libs.plugins.projectmagnest.kmp.library)
    alias(libs.plugins.projectmagnest.kmp.metro)
}

kotlin {
    android {
        namespace = "io.projectmagnest.connectivity"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":lib-common"))
        }
        androidMain.dependencies {
            implementation(libs.androidx.core.ktx)
        }
    }
}
