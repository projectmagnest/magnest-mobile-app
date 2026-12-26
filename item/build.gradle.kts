// :item — the domain of the item view: one image and its neighbours. No Compose, no ViewModels.
plugins {
    alias(libs.plugins.projectmagnest.feature.domain)
}

kotlin {
    android {
        namespace = "io.projectmagnest.item.domain"
    }

    sourceSets {
        commonMain.dependencies {
            // api: the images, their grid and the state of the server appear in the interactor.
            api(project(":content"))
            implementation(project(":files")) // preview addresses
        }
        commonTest.dependencies {
            implementation(project(":network")) // the current server
        }
    }
}
