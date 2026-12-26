// :collections — the domain of the collections feature: the list, and what of it stays on the phone. No Compose, no ViewModels.
plugins {
    alias(libs.plugins.projectmagnest.feature.domain)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "io.projectmagnest.collections.domain"
    }

    sourceSets {
        commonMain.dependencies {
            // api: the entries, their owner and the state of the server appear in the interactor.
            api(project(":content"))
            implementation(project(":auth")) // whose collections they are
            implementation(project(":files")) // preview addresses; what is kept on the phone
        }
        commonTest.dependencies {
            implementation(project(":network")) // the current server
        }
    }
}
