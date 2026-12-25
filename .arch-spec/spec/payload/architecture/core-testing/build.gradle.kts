// :core-testing — shared test fixtures for the kernel seams. Consumed ONLY from `commonTest` (the feature conventions add
// it there); never from main code.
plugins {
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.library)
}

kotlin {
    android {
        namespace = "{{ROOT_PACKAGE}}.coretesting"
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":lib-common")) // the fakes implement its seams
            api(libs.kotlinx.coroutines.test) // TestScope and TestDispatcher in public signatures
        }
    }
}
