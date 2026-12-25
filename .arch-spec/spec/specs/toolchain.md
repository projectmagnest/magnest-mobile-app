# Toolchain — last known-good set, safe upgrades, version-conditional gotchas

This is a **recommendation**, not a pin. It is the newest combination this spec was built and tested against.
The installer offers either this set (default) or "latest stable, then re-verify every gotcha below". This file
and `payload/foundation/gradle/libs.versions.toml` are the only places in the spec where version numbers appear.

Gotchas carry rule IDs **BUILD-30 and up** (area `BUILD`, see `20-build-system.md`). Each is written
version-conditionally so it stays true, or visibly stops applying, after an upgrade.

---

## 1. Last known-good set

| Item | Version | Notes |
|---|---|---|
| Kotlin | 2.5.0 | Multiplatform, Compose compiler and serialization plugins share this version |
| Gradle wrapper | 9.8.1 | newest release Kotlin's Gradle plugin supports (BUILD-45); `-bin`, `validateDistributionUrl=true` |
| Android Gradle Plugin | 9.4.1 | newest release Kotlin's Gradle plugin supports (BUILD-45); built-in Kotlin in `:androidApp` (BUILD-30) |
| Gradle daemon JVM | 21 | via `gradle/gradle-daemon-jvm.properties` + the foojay toolchain resolver plugin 1.0.0 in `settings.gradle.kts` |
| JDK on CI runners | 17 | `{{JDK_CI}}`; the daemon toolchain is provisioned separately |
| Java / Kotlin bytecode | 11 | `{{JVM_TARGET}}` |
| Xcode | 27.0 | the version this Kotlin line is tested with; needed for linking, iOS tests and the iOS app, not for the iOS compile |
| Metro (+ `metrox-viewmodel-compose`) | 1.6.1 | dependency injection; must support the Kotlin version (BUILD-46) |
| Compose Multiplatform | 1.12.2 | held below 1.13 (BUILD-47) |
| Compose Multiplatform Material 3 | 1.9.0 | own version line; newest stable release that does not pull in Compose 1.13 |
| navigation-compose (JetBrains) | 2.10.0 | string routes (type-safe routes rejected, ADR-0011); forces `compileSdk 37` (BUILD-35); Navigation 3 is out of scope |
| lifecycle (JetBrains: runtime-compose, viewmodel-compose) | 2.11.0 | shared modules |
| androidx.lifecycle (runtime-ktx, process) | 2.11.0 | Android code only |
| activity-compose | 1.13.1 | Android code only |
| core-ktx | 1.20.0 | Android code only; forces `compileSdk 37` (BUILD-35) |
| kotlinx-coroutines | 1.11.0 | `-core`, `-android` and `-test` |
| kotlinx-serialization-json | 1.13.0 | |
| Ktor client (core, OkHttp and Darwin engines, content negotiation, logging, mock engine) | 3.6.3 | Recommended `network` component; Coil's Ktor fetcher accepts any 3.x from 3.1 |
| Coil 3 | 3.6.3 | held below 3.7 (BUILD-39, BUILD-47); Recommended `images` component |
| androidx.startup (`startup-runtime`) | 1.2.0 | process-start initializers of Recommended `media-store` and `images` |
| Spotless Gradle plugin | 8.12.0 | runs ktlint (BUILD-26); configuration-cache compatible |
| ktlint | 1.8.0 | formatting rules of every Kotlin file; bump on its own, then `spotlessApply` once |
| Slack compose-lints | 1.6.1 | catalog entry only, opt-in (BUILD-25) |
| Turbine | 1.2.1 | |
| JUnit | 4.13.2 | `:androidApp` tests; shared tests use kotlin-test |
| Android SDK levels | `compileSdk 37`, `targetSdk 36`, `minSdk 24` | `{{COMPILE_SDK}}` / `{{TARGET_SDK}}` / `{{MIN_SDK}}` |
| iOS deployment target | 15.0 | `{{IOS_DEPLOYMENT_TARGET}}` |

`minSdk 24` without core-library desugaring has no `java.time`; see KERNEL-19 for the decision this forces.

## 2. How to upgrade safely

1. **Branch, clean build first.** Record the verification command of step 3 green on the current set.
2. **Pick the Kotlin version first**, then move one coupled group at a time, building and testing after each:
   1. **Kotlin + Compose compiler + serialization plugin + Metro together**: they share or follow the Kotlin version
      (BUILD-46). Then re-check BUILD-39 for every library built against a Kotlin stdlib;
   2. Gradle wrapper (`./gradlew wrapper --gradle-version …`, run twice so the wrapper jar updates too) and AGP, both
      **inside the range the Kotlin release documents** (BUILD-45). Re-check BUILD-30, BUILD-31, BUILD-43 and BUILD-48;
   3. Compose Multiplatform + its Material 3 + Coil + `compileSdk` (BUILD-47), then JetBrains lifecycle and navigation;
   4. AndroidX libraries of the Android code: check whether a new minimum `compileSdk` is required (BUILD-35);
   5. everything else.
3. **After each group**: `./gradlew --stop`, then `./gradlew clean :androidApp:assembleDebug testAndroidHostTest
   :androidApp:lintDebug checkModuleGraph compileKotlinIosArm64 compileKotlinIosSimulatorArm64`, and on a Mac with
   Xcode `iosSimulatorArm64Test` and the iOS app (KMP-02).
4. **Rewrite every gotcha** below that the upgrade invalidated (strike it as `~~BUILD-xx~~ (obsolete since …)` —
   IDs are never reused) and update the pin comments in the catalog.
5. **Update the table above** and the catalog in the same change; nothing else in the spec mentions versions.

## 3. Version-conditional gotchas

**BUILD-30** — **On AGP ≥ 9, Kotlin is built in, for `:androidApp` only.** Never apply `org.jetbrains.kotlin.android`
(and do not declare it in the catalog, BUILD-12); the Android application plugin compiles Kotlin. Shared modules are the
other case: they apply `org.jetbrains.kotlin.multiplatform` with `com.android.kotlin.multiplatform.library`, and never
`com.android.library` or `com.android.application`. Compiler options use `kotlin { compilerOptions { } }`; the
`kotlinOptions {}` DSL no longer exists.
*Why:* applying the standalone plugin on top of built-in Kotlin fails configuration or registers sources twice, and
the multiplatform plugin does not work together with the plain Android plugins on this line. That is also why the
Android app is a module of its own and `:shared` is a library.

**BUILD-31** — **On AGP ≥ 9, `CommonExtension` has no type parameters.** In convention code for `:androidApp`, take
`commonExtension: CommonExtension` and use property access (`defaultConfig.apply { }`,
`compileOptions.apply { }`, `buildFeatures.compose = true`), not the older lambda DSL
`commonExtension.defaultConfig { }`. Shared modules have **no** `CommonExtension` at all: configure
`KotlinMultiplatformAndroidLibraryTarget` inside `kotlin { }`.
*Why:* convention code copied from older references does not compile against the new API, and a lookup of
`CommonExtension` in a shared module fails at configuration time.

~~BUILD-32~~ (removed in v0.3: KSP only; the build has no KSP)

~~BUILD-33~~ (removed in v0.3: KSP only; the build has no KSP)

~~BUILD-34~~ (removed in v0.3: Hilt only; Metro replaces Hilt, see BUILD-46)

**BUILD-35** — **An AndroidX or JetBrains release can force `compileSdk`.** On the known-good set navigation-compose and
core-ktx require 37. `targetSdk` may stay one level lower; `ProjectConfig.COMPILE_SDK` carries a comment naming the
library that forces it (BUILD-06). The machine needs the matching SDK platform installed.
*Why:* `compileSdk` and `targetSdk` are independent; raising `targetSdk` changes runtime behaviour and must be
a deliberate decision, raising `compileSdk` does not.

**BUILD-36** — **The convention-side `Project.libs` accessor MUST be `internal`** (BUILD-07).
*Why:* on current Gradle a public extension named `libs` on the build-logic classpath shadows the generated
type-safe accessor in every module's build script.

~~BUILD-37~~ (removed in v0.3: a KSP limit; the build has no KSP)

**BUILD-38** — **Never write the two characters slash-star inside a KDoc or block comment** (e.g. a path glob
like `` `/v1/items/*` `` — write `` `/v1/items/...` ``). Kotlin block comments nest, so the comment swallows the
rest of the file.
*Why:* everything after the comment disappears, so the compiler reports unresolved names or missing bindings in
**other** files; the only direct tell is "Unclosed comment" on the last line of the file.

**BUILD-39** — **A library built with a newer Kotlin can be unreadable by an older compiler, on both platforms.** On
Android it fails with "incompatible metadata version"; the iOS artifacts (klibs) have their own compatibility check, so a
library MUST be compiled for Android **and** iOS before its upgrade is accepted. Metro is held to the same check
(BUILD-46). Coil is no longer pinned to an old Kotlin line; what holds it back now is Compose (BUILD-47). When an
upgrade does not fit, pin the library with a catalog comment and move it together with Kotlin.
*Why:* the error points at the library, not at the Kotlin version that is actually the constraint, and a green Android
build says nothing about the iOS artifacts.

~~BUILD-40~~ (removed in v0.3: Hilt only; Metro generates no Java)

**BUILD-41** — **Configuration-cache-safe reads only** (BUILD-14): `providers.fileContents(…)`,
`providers.gradleProperty(…)`, `providers.environmentVariable(…)`; never `File.readText()` or
`System.getenv()` at configuration time.
*Why:* on Gradle ≥ 8 with the configuration cache on, untracked inputs make cached configurations stale.

~~BUILD-42~~ (removed in v0.3: Hilt only; `metroViewModel()` replaces `hiltViewModel()`)

**BUILD-43** — **On AGP ≥ 9, R8 is configured with the `optimization { enable = … }` DSL** (replacing
`isMinifyEnabled`), and keep rules live in the AGP-expected location for that version
(`src/main/keepRules/*.keep` on the known-good set). The AGP 9.2 line also demanded
`android.r8.gradual.support=true` in `gradle.properties`; the known-good one builds a shrunk release without it. Re-check
all of this on every AGP upgrade (BUILD-22).
*Why:* rules in a location AGP no longer reads are silently ignored.

**BUILD-44** — **Shared modules use Compose resources (`Res`), not `R`.** Strings, images and fonts live in
`src/commonMain/composeResources/`. The `.kmp.compose` convention sets the package of each module's class to
`{{ROOT_PACKAGE}}.<module without dashes>.resources`, and `Res` stays `internal`: a module that needs another module's
text gets it through that module's API. On Android the convention also sets `androidResources.enable = true`; without it
the build is green, the resources are missing from the APK, and the first `stringResource` call crashes. `R` remains for
what only Android reads (manifest, themes, launcher icon), and is non-transitive.
*Why:* `R` does not exist on iOS. The default resource package starts with the project name, so it would change with a
rename; and the missing-resources case is found neither by the compiler nor by lint.

**BUILD-45** — **Kotlin's Gradle plugin documents a range of supported Gradle and AGP versions; stay inside it.** The
catalog holds AGP and the Gradle wrapper at the top of that range even when newer stable releases exist, and says so in
a comment. Look the range up in the Kotlin Multiplatform compatibility guide before moving either.
*Why:* outside the range the build may work and still break in one task or target; the failure then looks like a
problem of the project.

**BUILD-46** — **Metro is a compiler plugin, so each release supports a range of Kotlin versions.** Before moving
Kotlin, check Metro's compatibility table and move both in one commit. No Metro release for a Kotlin version means that
Kotlin version waits.
*Why:* compiler plugins use compiler internals without a stable API: a mismatch crashes the compiler or fails every
module that has a binding.

**BUILD-47** — **Compose Multiplatform ≥ 1.13 requires `compileSdk` 37.1**, a minor SDK platform that is installed
separately from 37.0. Until the project moves there, Compose Multiplatform, its Material 3 and Coil (≥ 3.7 pulls in the
same Compose release) are held back in the catalog. Upgrade path: install the platform, then raise `compileSdk` (with its
minor level), Compose Multiplatform, Material 3 and Coil in one commit.
*Why:* a single library that pulls in the newer Compose raises it for the whole graph, and the build then fails in the
Android metadata check of modules that did not change.

**BUILD-48** — **Shared modules need `com.android.lint` applied**; the `.kmp.library` convention does it. The Android
multiplatform library plugin alone does not analyse `androidMain`: `:androidApp:lintDebug` skips that code and stays green.
The lint options are the ones in the `lint { }` block of the Android target.
*Why:* a call above `minSdk` in a shared module passed lint without the plugin and failed with it. A gate that silently
covers less than it claims is worse than none. Re-check it on every AGP upgrade.
