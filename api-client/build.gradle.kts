// :api-client — the Magnest server's API as Kotlin, generated at build time from openapi/magnest-api.yaml. Used by data layers only:
// its types never reach a domain model or the UI. It has no client of its own: the generated classes get the one of `ApiClient.exchange`.
plugins {
    alias(libs.plugins.projectmagnest.kmp.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.projectmagnest.kmp.openapi)
}

openApiClient {
    description = layout.projectDirectory.file("openapi/magnest-api.yaml")
    packageName = "io.projectmagnest.apiclient"
    // By tag of the description. `Items` does not compile with this generator (a query parameter named `in`), see the network skill.
    apis = listOf("AppToken", "Collections", "HiddenCollections", "Images", "Library", "Sections", "Server", "Trash")
    // Since API 1.5.0. A server with 1.4.0 does not send them, and the app works with it.
    optionalFields.put("Collection", listOf("sectionCount", "imagesOutsideSections", "hidden"))
}

kotlin {
    android {
        namespace = "io.projectmagnest.apiclient"
    }

    sourceSets {
        commonMain.dependencies {
            // api: the generated classes take an HttpClient and return serializable models.
            api(libs.ktor.client.core)
            api(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
        commonTest.dependencies {
            implementation(libs.ktor.client.mock)
        }
    }
}
