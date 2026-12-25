plugins {
    // The shared host: targets, Compose, Metro, the iOS framework and `generateIosVersionConfig` (BUILD-03, KMP-07).
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.shared)
}

kotlin {
    android {
        namespace = "{{ROOT_PACKAGE}}.shared"
    }

    sourceSets {
        commonMain.dependencies {
            // Modules and features the shared host aggregates. The installer merges lines into this block; keep the
            // markers.
            // <arch-spec:shared-dependencies>
            // </arch-spec:shared-dependencies>
        }
    }
}
