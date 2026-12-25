// :feature-api — the contract every feature implements and the registry the host iterates. Every
// `:x-ui-api` module depends on this and nothing else.
plugins {
    alias(libs.plugins.{{CONVENTION_PREFIX}}.kmp.library)
}

kotlin {
    android {
        namespace = "{{ROOT_PACKAGE}}.featureapi"
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":lib-common")) // UrlEncoder, for the route builders of every `:x-ui-api`
            api(libs.navigation.compose) // NavGraphBuilder / NavHostController appear in the FeatureApi signature
        }
    }
}
