pluginManagement {
    // The convention plugins (`projectmagnest.*`) come from this composite build, resolved by id.
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    // Lets Gradle provision the daemon JVM pinned in gradle/gradle-daemon-jvm.properties. The version is inline
    // because the version catalog is not available inside the settings `plugins {}` block.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    // Modules may not declare their own repositories: every dependency resolves from this one list.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "magnest"

// One include per line. The installer merges module lines into this block; keep the markers.
// <arch-spec:includes>
include(":androidApp")
include(":shared")
include(":lib-common")
include(":lib-ui")
include(":feature-api")
include(":core-testing")
include(":network")
include(":api-client")
include(":server")
include(":auth")
include(":files")
include(":local-images")
include(":upload-queue")
include(":content")
include(":images")
include(":editing")
include(":connectivity")
include(":connect-ui-api")
include(":connect-ui")
include(":connect")
include(":library-ui-api")
include(":library-ui")
include(":library")
include(":settings-ui-api")
include(":settings-ui")
include(":settings")
include(":saving-ui-api")
include(":saving-ui")
include(":saving")
include(":collections-ui-api")
include(":collections-ui")
include(":collections")
include(":item-ui-api")
include(":item-ui")
include(":item")
include(":trash-ui-api")
include(":trash-ui")
include(":trash")
include(":home-ui-api")
include(":home-ui")
// </arch-spec:includes>
