plugins {
    alias(libs.plugins.projectmagnest.android.application)
    alias(libs.plugins.projectmagnest.android.application.compose)
}

// versionName and versionCode are set by the application convention from version.properties, the one version both apps
// share (BUILD-17..19).

// --- Signing -------------------------------------------------------------------------------------------
// Each value resolves from the local keystore.properties first (IDE / local builds), then from CI
// environment variables. When all four are present BOTH debug and release are signed with that key, so a
// build launched from the IDE matches CI artifacts. With no keystore, release falls back to the debug key:
// keyless builds still succeed (they just cannot be published).
private val localKeystoreProps: Map<String, String> = providers
    .fileContents(rootProject.layout.projectDirectory.file("keystore.properties"))
    .asText.orNull
    ?.lineSequence()
    ?.mapNotNull { line ->
        val t = line.trim()
        if (t.isEmpty() || t.startsWith("#") || !t.contains('=')) {
            null
        } else {
            t.substringBefore('=').trim() to t.substringAfter('=').trim()
        }
    }
    ?.toMap()
    ?: emptyMap()

private fun signingValue(propKey: String, envKey: String): String? =
    localKeystoreProps[propKey] ?: providers.environmentVariable(envKey).orNull

val ksStorePath: String? = signingValue("storeFile", "KEYSTORE_FILE")
    ?: "magnest-release.jks".takeIf { localKeystoreProps.isNotEmpty() }
val ksStorePassword: String? = signingValue("keystorePassword", "KEYSTORE_PASSWORD")
val ksKeyAlias: String? = signingValue("keyAlias", "KEY_ALIAS")
val ksKeyPassword: String? = signingValue("keyPassword", "KEY_PASSWORD")
val hasReleaseSigning: Boolean =
    ksStorePath != null && ksStorePassword != null && ksKeyAlias != null && ksKeyPassword != null

android {
    namespace = "io.projectmagnest.app"

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = rootProject.file(ksStorePath!!)
                storePassword = ksStorePassword
                keyAlias = ksKeyAlias
                keyPassword = ksKeyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "io.projectmagnest.app"
    }

    buildTypes {
        val sharedSigning = signingConfigs.getByName("release").takeIf { hasReleaseSigning }
        debug {
            sharedSigning?.let { signingConfig = it }
        }
        release {
            // R8 is OFF by default — a deliberate choice for a young codebase: a shrinker that silently
            // strips a reflectively-used class fails only at runtime, on the release build nobody runs
            // daily. To turn it on (record the decision in an ADR, and have a release smoke test first):
            //   1. `enable = true` here;
            //   2. keep rules in src/main/keepRules/rules.keep (AGP reads every file in that directory).
            optimization {
                enable = false
            }
            signingConfig = sharedSigning ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":shared")) // the shared host: graph, navigation, host chrome; this app only starts it

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen) // Android's own splash, before the first screen of the app
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Modules only the Android app sees (e.g. debug-only drivers). The installer merges lines into this block; keep the
    // markers.
    // <arch-spec:app-dependencies>
    implementation(project(":lib-ui")) // the theme mode, for the colour of the system-bar icons
    // </arch-spec:app-dependencies>
}
