# Build system — build-logic, catalog, root files, versioning, signing (component: foundation)

Rules for every Gradle file and for what makes a module multiplatform. Spec: `.arch-spec/spec/specs/20-build-system.md`,
`.arch-spec/spec/specs/25-multiplatform.md`. Catalog-only versions
(BUILD-10) is a golden rule in `SKILL.md`; version-conditional gotchas are in the toolchain reference.

Contents: 1. Layout · 2. Convention plugins · 3. Catalog · 4. Root files · 5. Test defaults ·
6. Versioning · 7. Signing · 8. Release optimization, module graph check, lint and formatting · 9. Recipes ·
10. Multiplatform rules

---

## 1. Layout

```
settings.gradle.kts            pluginManagement { includeBuild("build-logic") }, repositories, includes
build.gradle.kts               every plugin alias declared `apply false`, nothing else
gradle.properties              configuration cache, JVM args — each with a comment
gradle/libs.versions.toml      the only place versions live
version.properties             VERSION_NAME=MAJOR.MINOR.PATCH, the version of both apps
androidApp/                    the thin Android app: signing, build types, lint baseline
shared/                        the shared host and the one iOS framework
iosApp/                        the Xcode project; Configuration/Version.xcconfig is generated
keystore.properties.template   committed; the real keystore.properties is gitignored
build-logic/settings.gradle.kts            shares ../gradle/libs.versions.toml as `libs`
build-logic/convention/build.gradle.kts    kotlin-dsl; plugin APIs compileOnly; gradlePlugin { register … }
build-logic/convention/src/main/kotlin/    ProjectConfig.kt, AppVersion.kt, KotlinMultiplatform.kt,
                                           ComposeMultiplatform.kt, CodeQuality.kt, *ConventionPlugin.kt, …
```

**BUILD-01** — Shared build configuration lives only in the `build-logic` included build as convention
plugins applied by id; no `apply(from = …)` scripts, no `buildSrc`, no `subprojects {}` / `allprojects {}`.
*Why:* convention plugins are typed, compiled, cached and configuration-cache friendly; the alternatives hide
where a setting comes from.
<!-- origin: arch-spec BUILD-01 -->

**BUILD-02** — `build-logic/settings.gradle.kts` imports the root catalog as `libs`, and the convention module
declares the Gradle plugins its code compiles against as `compileOnly` catalog dependencies; a plugin only applied by
id (Metro) needs no entry.
*Why:* one catalog for both builds means one version per tool; `compileOnly` lets the root build supply the
real plugin versions so the two never disagree at runtime.
<!-- origin: arch-spec BUILD-02 -->

## 2. Convention plugins

| Plugin id | Class | Applies / configures |
|---|---|---|
| `projectmagnest.android.application` | AndroidApplicationConventionPlugin | `:androidApp`: `com.android.application`, SDK + Java levels, version, lint, test defaults |
| `projectmagnest.android.application.compose` | AndroidApplicationComposeConventionPlugin | Compose compiler + Compose Multiplatform artifacts |
| `projectmagnest.kmp.library` | KmpLibraryConventionPlugin | multiplatform + Android library + lint plugins; targets Android, `iosArm64`, `iosSimulatorArm64`; test defaults |
| `projectmagnest.kmp.compose` | KmpComposeConventionPlugin | common Compose artifacts, `Res` package, resource packaging on Android |
| `projectmagnest.kmp.metro` | KmpMetroConventionPlugin | the Metro compiler plugin |
| `projectmagnest.kmp.shared` | KmpSharedConventionPlugin | `:shared` only: the three above, the iOS framework, `explicitApi()`, `generateIosVersionConfig` |
| `projectmagnest.feature.api` | FeatureApiConventionPlugin | `.kmp.library` + `api(:feature-api)` — a feature contract `:x-ui-api` |
| `projectmagnest.feature.ui` | FeatureUiConventionPlugin | `.kmp.library` + `.compose` + `.metro`, `:lib-ui`, navigation, lifecycle, `metroViewModel()`, test `:core-testing` |
| `projectmagnest.feature.domain` | FeatureDomainConventionPlugin | `.kmp.library` + `.metro`, `:lib-common`, test `:core-testing` |

A shared module has **one** Android variant: no build types, no flavors, no `BuildConfig`. Android settings go into
`kotlin { android { } }`, dependencies into a source set (`commonMain`, `androidMain`, `iosMain`, `commonTest`).

**BUILD-03** — The build ships exactly the conventions in the table above; more are added only through the
recipe in section 9. Feature-trio modules apply their role convention (`feature.api` / `feature.ui` /
`feature.domain`) alone; other modules combine the platform ones. *Why:* the Android plugin for shared modules has
opt-ins that fail silently when forgotten (host tests, resources, lint); without role conventions every feature copies
the same plugin set and baseline edges.
<!-- origin: arch-spec BUILD-03 -->

**BUILD-04** — A module build file is declarative: plugin aliases, the namespace, dependencies per source set. It never
sets what a convention owns (targets, SDK levels, Java version, Compose artifacts, the Metro plugin, test defaults, the
framework). *Why:* duplicated settings diverge silently: one module without an iOS target breaks its consumers, not
itself.
<!-- origin: arch-spec BUILD-04 -->

```kotlin
plugins {
    alias(libs.plugins.projectmagnest.feature.ui)   // brings library + compose + metro + :lib-ui + navigation
}

kotlin {
    android { namespace = "io.projectmagnest.orders.ui" }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":orders-ui-api"))
            implementation(project(":orders"))
        }
    }
}
```
A non-feature module lists platform conventions instead: `.kmp.library`, then `.kmp.compose`, then `.kmp.metro`.

**BUILD-05** — `.kmp.compose` and `.kmp.metro` are listed after `.kmp.library`, and `.android.application.compose` after
`.android.application`; applied alone they fail fast with a clear message. *Why:* they configure what the base
convention creates; the lookup fails obscurely without it.
<!-- origin: arch-spec BUILD-05 -->

**BUILD-06** — SDK levels and the iOS deployment target live in the one ProjectConfig object in `build-logic`, each with a
comment saying what forces its value; Xcode reads the deployment target from the generated `Version.xcconfig`. *Why:*
the compile SDK is often forced by a library, and the comment stops a "cleanup" from lowering it; a target typed into
Xcode drifts from the one the shared code is built for.
<!-- origin: arch-spec BUILD-06 -->

**BUILD-07** — Convention code reaches the catalog through an `internal` `Project.libs` extension with string
lookups (`libs.findLibrary("junit").get()`). *Why:* a public extension leaks onto every module's build-script
classpath and shadows Gradle's generated type-safe `libs` accessor.
<!-- origin: arch-spec BUILD-07 -->

**BUILD-08** — Convention classes live in the default package of the convention module, are named
`<Family><Thing>ConventionPlugin` (`Android…`, `Kmp…`, `Feature…`), and share helpers as `internal fun Project.configureX(…)`.
*Why:* a predictable shape lets a new convention be added by analogy.
<!-- origin: arch-spec BUILD-08 -->

**BUILD-09** — Adding a convention means: the class, its `register(…)` entry with id
`projectmagnest.kmp.<name>` (`.android.<name>` for the Android app, `.feature.<role>`), a catalog plugin marker with `version = "unspecified"`, and an update
of the table above — in one change. *Why:* the `unspecified` marker is how a module applies an included-build
plugin through `libs.plugins.*`.
<!-- origin: arch-spec BUILD-09 -->

## 3. Catalog

**BUILD-11** — Catalog entries are grouped under comment headers by concern (build-logic classpath, DI,
coroutines, androidx, Compose, testing, then one header per Recommended component). A version pinned below
latest carries its reason directly above it, including what must change before it may move. *Why:* a pin
without a reason gets "upgraded" by the next agent and breaks the build in a way that takes hours to trace.
<!-- origin: arch-spec BUILD-11 -->

**BUILD-12** — The catalog never declares a plugin that must not be applied (the standalone Kotlin Android
plugin, BUILD-30) and keeps no unused entries. *Why:* a declared alias is an invitation; unused entries rot
and mislead upgrades.
<!-- origin: arch-spec BUILD-12 -->

## 4. Root files

**BUILD-13** — Root files: settings use `FAIL_ON_PROJECT_REPOS` and restrict `google()` to Android / Google /
AndroidX groups; the root build declares **every** plugin alias any module applies with `apply false`;
`gradle.properties` comments each flag; the root `.gitignore` excludes the keystore and its properties, and
every module (and `build-logic`) has its own `.gitignore` with `/build`. *Why:* modules declaring repositories
make resolution non-deterministic; a plugin not declared at the root loads in a separate classloader.
<!-- origin: arch-spec BUILD-13 -->

**BUILD-14** — The configuration cache stays on, so scripts and conventions read files only through
`providers.fileContents(…)` and properties through `providers.gradleProperty(…)` /
`providers.environmentVariable(…)` — never `File(…).readText()` or `System.getenv()` at configuration time.
*Why:* a direct read is not tracked; a pipeline that rewrites `version.properties` and then builds would reuse
a stale configuration.
<!-- origin: arch-spec BUILD-14 -->

## 5. Test defaults

**BUILD-15** — The conventions own the test defaults. Shared tests live in `commonTest` and run twice: on the JVM
(`./gradlew testAndroidHostTest`) and on the iOS simulator (`iosSimulatorArm64Test`, needs Xcode). kotlin-test,
kotlinx-coroutines-test and Turbine are there already; modules add only their own test deps. `androidHostTest` and
`iosTest` are for platform code. `:androidApp` keeps `src/test` with JUnit. *Why:* the Android plugin for shared modules
has no JVM tests unless asked (`withHostTest`), so without the convention `commonTest` compiles and never runs there;
`isReturnDefaultValues` keeps `android.util.Log` from throwing "not mocked".
<!-- origin: arch-spec BUILD-15 -->

**BUILD-16** — Kotlin compiler options are set only with `kotlin { compilerOptions { } }` inside a convention.
*Why:* the legacy `kotlinOptions {}` DSL is gone under built-in Kotlin, and per-module flags diverge.
<!-- origin: arch-spec BUILD-16 -->

## 6. Versioning

**BUILD-17** — `version.properties` holds exactly `VERSION_NAME=MAJOR.MINOR.PATCH`; it is the single source of
the version of **both** apps (bumped by the release pipeline, or by a pull request when no pipeline bumps it). The
Android convention reads it; for iOS `./gradlew generateIosVersionConfig` writes `iosApp/Configuration/Version.xcconfig`
(gitignored) and MUST run before `xcodebuild`, not in a build phase. *Why:* a version typed into a build file or into
Xcode is bumped by hand and forgotten; Xcode reads build settings before it runs any phase.
<!-- origin: arch-spec BUILD-17 -->

**BUILD-18** — The build number is derived, never stored: `(major * 100_000 + minor * 1_000 + patch) * 10`
(major, minor ≤ 99; patch ≤ 999; trailing digit reserved). It is Android's `versionCode` and the default iOS build
number; `-PversionCodeOverride` and `-PiosBuildNumberOverride` replace them separately. *Why:* a derived code grows
whenever the version name grows; App Store Connect also wants a higher number for each new upload of one version.
<!-- origin: arch-spec BUILD-18 -->

**BUILD-19** — Every build except the release pipeline's (`-PreleaseBuild=true`) is marked `-test`: on Android as a
suffix of `versionName`, on iOS only in the separate `APP_VERSION_LABEL`. *Why:* a tester can tell a release build from
a test build on the About screen; an iOS version string accepts integers and dots only.
<!-- origin: arch-spec BUILD-19 -->

## 7. Signing

**BUILD-20** — Signing values resolve per key from the local gitignored `keystore.properties` first, then from
the environment (`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`);
`keystore.properties.template` documents the keys. *Why:* developers sign from a file, CI from secrets, with
one code path for both.
<!-- origin: arch-spec BUILD-20 -->

**BUILD-21** — With all four values present both debug and release are signed with that key; with any
missing, release falls back to the debug key. A keystore or its properties file is never committed, and
agents never create keys. *Why:* identical signatures let an IDE build update over a CI artifact without
losing data; the fallback keeps keyless builds green until signing is set up (a deferred item).
<!-- origin: arch-spec BUILD-21 -->

## 8. Release optimization

**BUILD-22** — Turning R8 on for release is an explicit, recorded decision (an ADR), never a template default.
The shipped default is off, with the reason next to the setting in `androidApp/build.gradle.kts`. Enabling it needs
keep rules for reflection-based code in `androidApp/src/main/keepRules/rules.keep` and a release smoke test on a
device first.
Never use a runtime class (`x::class`, `simpleName`) as a key: R8 merges small classes of the same shape.
*Why:* R8 failures surface at runtime, on the build nobody runs daily.
<!-- origin: arch-spec BUILD-22 -->

**BUILD-23** — No product flavors by default, and shared modules cannot have any (nor build types or `BuildConfig`).
A value that differs per environment or build is injected by the host from one DI module (MOD-15). Flavors, if ever, go
into `:androidApp`; the iOS counterpart is an Xcode configuration. *Why:* flavors multiply every task and CI minute;
injection is the one mechanism that works the same on both platforms.
<!-- origin: arch-spec BUILD-23 -->

### Module graph check

**BUILD-24** — Every module gets `checkModuleGraph` from the library / application convention, hooked into
`check`: it fails on a project edge, in any source set, that breaks the module rules (MOD-01, MOD-07, MOD-09, MOD-10, MOD-11,
MOD-19) and names the rule. The rules are the pure `ModuleGraphRules` object, unit-tested with
`./gradlew :build-logic:convention:test`; the task only collects edges as strings at configuration time
(BUILD-14). *Why:* dependency direction is the load-bearing rule; a red build cannot be ignored, prose can.
<!-- origin: arch-spec BUILD-24 -->

### Lint and formatting

**BUILD-25** — Android Lint is configured by the conventions: `abortOnError`, XML + SARIF reports, and only
time-dependent checks disabled (`GradleDependency`, `NewerVersionAvailable`, `AndroidGradlePluginVersion`) plus
`OldTargetApi` (BUILD-35). Run it as `./gradlew :androidApp:lintDebug` — it covers the
Android code of every module (`checkDependencies`), never `iosMain`. `androidApp/lint-baseline.xml` was rendered empty: fix a finding, or suppress the one line with
`@SuppressLint` / `tools:ignore` and a comment saying why; never add it to the baseline. Extra Compose rules are
opt-in: `lintChecks(libs.compose.lints)` in the compose conventions. *Why:* a baseline that absorbs new
findings switches lint off silently; a finding that depends on the date trains everyone to ignore red.
<!-- origin: arch-spec BUILD-25 -->

**BUILD-26** — ktlint, through Spotless, formats `src/**/*.kt` of every source set and module `*.gradle.kts` by the root
`.editorconfig` (also read by the IDE): `./gradlew spotlessApply` fixes, `spotlessCheck` (part of `check`)
verifies. `.editorconfig` disables only import ordering and signature joining, which cannot hold for code
generated with install-time names. A ktlint upgrade is its own change plus one `spotlessApply`. *Why:* style
stops drifting between sessions and review diffs stay about behaviour.
<!-- origin: arch-spec BUILD-26 -->

## 9. Recipes

**Add a library**: add the version under the right `[versions]` header (with a pin reason if pinned), the
library under the right `[libraries]` header, then `implementation(libs.<alias>)` in the source set that imports
it — never in a module that does not (MOD-02).

**Add a convention**: write `Kmp<Thing>ConventionPlugin` (default package, helpers as internal
extensions), register it in `build-logic/convention/build.gradle.kts`, add the catalog marker
`projectmagnest-kmp-<thing> = { id = "projectmagnest.kmp.<thing>", version = "unspecified" }`
(a module-role convention uses `.feature.<role>` / `-feature-<role>`), update the table in section 2 and this
skill's changelog. Never remove or repurpose an id: older build files still apply it (BUILD-09).

**Change what every feature module gets** (a test dependency for all UI modules, a new baseline edge): edit the
`feature.*` convention, not the feature build files.

**Verify a build change**: `./gradlew help` (configuration), then
`./gradlew spotlessApply` and `./gradlew :androidApp:assembleDebug testAndroidHostTest spotlessCheck checkModuleGraph
:androidApp:lintDebug compileKotlinIosArm64 compileKotlinIosSimulatorArm64` (plus `:build-logic:convention:test` after
editing `build-logic`);
run it twice — the second run must reuse the configuration cache.

## 10. Multiplatform rules

**KMP-01** — `commonMain` / `commonTest` import no platform API (`android.*`, `java.*`, `platform.*`). A platform feature
is an interface in `commonMain` with one implementation in `androidMain` and one in `iosMain`, each bound to the
interface there. `expect` / `actual` only where an interface cannot work, with a comment. *Why:* an interface can be
faked and replaced; and `java.util.UUID` in `commonMain` compiles for Android and fails only on iOS.
<!-- origin: arch-spec KMP-01 -->

**KMP-02** — Every pull request compiles and tests both platforms. The local minimum before a commit that touches
`commonMain` or `iosMain` is `./gradlew testAndroidHostTest compileKotlinIosArm64 compileKotlinIosSimulatorArm64` (no
Xcode needed); `iosSimulatorArm64Test` and the `iosApp` build need a Mac with Xcode. Say so when they did not run. *Why:*
a green Android build proves nothing about iOS.
<!-- origin: arch-spec KMP-02 -->

**KMP-03** — Modules a second entry point needs (network, auth and connectivity, when installed) work without the UI: no Compose, project
edges only to `:lib-common` and to each other. `checkModuleGraph` enforces it (list `HEADLESS` in
`ModuleGraphRules`). *Why:* a share extension on iOS is a separate process with a small memory limit; one import
of Compose compiles and the system kills it.
<!-- origin: arch-spec KMP-03 -->

> **Project override** — KMP-03 — 2026-12-25
> Rule: `:api-client`, `:server`, `:files`, `:local-images`, `:upload-queue` and `:content` belong to these modules too.
> Reason: a native share screen has to check and send images, and needs all of them for it.

**KMP-07** — `:shared` builds the one iOS framework (`Shared`, static). Only what Swift calls is `public`
(`explicitApi()`), nothing is `export`ed, and no other module declares a framework. *Why:* two Kotlin frameworks carry two
runtimes and two copies of shared types; everything public becomes an Objective-C header Swift code starts to use.
<!-- origin: arch-spec KMP-07 -->
