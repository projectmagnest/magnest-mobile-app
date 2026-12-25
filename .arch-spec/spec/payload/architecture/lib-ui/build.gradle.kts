// :lib-ui — the Compose toolkit every `:x-ui` module builds on: the design system ({{THEME_PREFIX}}Theme), host chrome (top
// bar, top snackbar), the base UI kit, BaseViewModel and navigation helpers. It re-exports :lib-common and
// :feature-api, so a UI module depends on this one alone.
plugins {
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.library)
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.compose)
}

kotlin {
    android {
        namespace = "{{ROOT_PACKAGE}}.libui"
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":lib-common"))
            api(project(":feature-api"))
            // BaseViewModel is part of this module's API, so its supertype must be visible to consumers.
            api(libs.lifecycle.viewmodel.compose)
            api(libs.lifecycle.runtime.compose)
        }
        commonTest.dependencies {
            implementation(project(":core-testing"))
        }
    }
}
