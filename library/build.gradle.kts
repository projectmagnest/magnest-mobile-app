// :library — the feature's domain: the user's images as the server lists them, and the newest ones kept on the phone (MOB-LIB-2, 13).
// No Compose, no ViewModels, so it is testable without UI.
plugins {
    alias(libs.plugins.projectmagnest.feature.domain)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "io.projectmagnest.library.domain"
    }

    sourceSets {
        commonMain.dependencies {
            // api: the images, their owner and the state of the server appear in the interactor.
            api(project(":content"))
            implementation(project(":auth")) // whose library it is
            implementation(project(":upload-queue")) // the number at the mark
            implementation(project(":files")) // preview addresses; what is kept on the phone
        }
        commonTest.dependencies {
            implementation(project(":network")) // the current server
        }
    }
}
