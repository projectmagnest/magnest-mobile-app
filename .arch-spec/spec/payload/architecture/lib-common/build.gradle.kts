// :lib-common — the kernel every module may depend on: logging, flow-scoped state, app foreground state and the
// dispatcher / clock seams. No Compose, no UI, no navigation.
plugins {
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.library)
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.metro)
}

kotlin {
    android {
        namespace = "{{ROOT_PACKAGE}}.libcommon"
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core) // StateFlow and CoroutineDispatcher in public signatures
        }
        androidMain.dependencies {
            implementation(libs.kotlinx.coroutines.android) // Dispatchers.Main
            implementation(libs.androidx.lifecycle.process) // AppForegroundWatch observes the whole process
        }
    }
}
