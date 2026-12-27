// :editing — what several features show when the user changes images and collections: choosing collections, the field for a new name, the
// question before typed text is given up, and the message with "Undo". The changes themselves are made by :content.
plugins {
    alias(libs.plugins.projectmagnest.kmp.library)
    alias(libs.plugins.projectmagnest.kmp.compose)
    alias(libs.plugins.projectmagnest.kmp.metro)
}

kotlin {
    android {
        namespace = "io.projectmagnest.editing"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":lib-ui"))
            implementation(project(":lib-common"))
            // api: why a name or a change was refused is part of what this module shows.
            api(project(":content"))
        }
        commonTest.dependencies {
            implementation(project(":core-testing"))
        }
    }
}
