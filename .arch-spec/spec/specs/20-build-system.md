# 20 — Build system: build-logic, catalog, versioning, signing (BUILD)

Tier: **Core** (component `foundation`). Version numbers and version-conditional gotchas live in
`toolchain.md` (rules BUILD-30 and up); what makes a module multiplatform is in `25-multiplatform.md` (KMP).
Placeholders: `{{CONVENTION_PREFIX}}`, `{{CONVENTION_PREFIX_PASCAL}}`,
`{{COMPILE_SDK}}`, `{{TARGET_SDK}}`, `{{MIN_SDK}}`, `{{IOS_DEPLOYMENT_TARGET}}`, `{{JVM_TARGET}}`, `{{KEYSTORE_FILE}}`.

Contents: 1. Layout · 2. Convention plugins · 3. Catalog · 4. Root files · 5. Test defaults · 6. Versioning ·
7. Signing · 8. Release optimization · 9. Module graph check · 10. Lint and formatting

---

## 1. Layout

```
settings.gradle.kts            pluginManagement { includeBuild("build-logic") }, repositories, includes
build.gradle.kts               every plugin alias declared `apply false`, nothing else
gradle.properties              config cache, JVM args
.editorconfig                  formatting for the IDE and ktlint (BUILD-26)
gradle/libs.versions.toml      THE only place versions live
version.properties             VERSION_NAME=MAJOR.MINOR.PATCH (CI-owned), the version of both apps
keystore.properties.template   committed; the real keystore.properties is gitignored
androidApp/                    the thin Android app: signing, build types, lint-baseline.xml (BUILD-25)
shared/                        the shared host and the one iOS framework (KMP-07)
iosApp/                        the Xcode project; Configuration/Version.xcconfig is generated (BUILD-17)
build-logic/
  settings.gradle.kts          shares ../gradle/libs.versions.toml as `libs`
  convention/build.gradle.kts  `kotlin-dsl`; tooling deps compileOnly; gradlePlugin { plugins { register… } }
  convention/src/main/kotlin/  ProjectConfig.kt, AppVersion.kt, KotlinMultiplatform.kt, ComposeMultiplatform.kt,
                               KotlinAndroid.kt, AndroidCompose.kt, CodeQuality.kt, ModuleGraphRules.kt,
                               CheckModuleGraphTask.kt, *ConventionPlugin.kt
  convention/src/test/kotlin/  AppVersionTest.kt, ModuleGraphRulesTest.kt
```

**BUILD-01** — Shared build configuration MUST live in a `build-logic` **included build** (composite build,
`pluginManagement { includeBuild("build-logic") }`) that contributes convention plugins by id. There are no
shared `apply(from = …)` scripts, no `buildSrc`, no `subprojects {}` / `allprojects {}` blocks
(see ADR-0010).
*Why:* convention plugins are typed, compiled, cached and config-cache friendly; script plugins and
cross-project configuration are none of these and hide where a setting comes from.

**BUILD-02** — `build-logic/settings.gradle.kts` MUST import the root catalog
(`versionCatalogs { create("libs") { from(files("../gradle/libs.versions.toml")) } }`) and
`build-logic/convention/build.gradle.kts` MUST declare the Gradle plugins its code compiles against (Android, Kotlin,
Compose compiler, Compose Multiplatform, Spotless) as `compileOnly` catalog dependencies. A plugin that is only
applied by id (Metro) needs no entry there.
*Why:* one catalog for both builds means one version per tool; `compileOnly` lets the consuming build supply
the real plugin versions so the two never disagree at runtime.

## 2. Convention plugins

**BUILD-03** — The build ships exactly these conventions (add more only through BUILD-09):

| Plugin id | Applies | Configures |
|---|---|---|
| `{{CONVENTION_PREFIX}}.android.application` | `com.android.application` | `:androidApp` only: `configureKotlinAndroid`, `targetSdk`, version (BUILD-17..19), test defaults (BUILD-15), lint (BUILD-25, host), Spotless (BUILD-26), `checkModuleGraph` (BUILD-24) |
| `{{CONVENTION_PREFIX}}.android.application.compose` | Compose compiler plugin | `configureAndroidCompose`, on the Compose Multiplatform artifacts |
| `{{CONVENTION_PREFIX}}.kmp.library` | `org.jetbrains.kotlin.multiplatform`, `com.android.kotlin.multiplatform.library`, `com.android.lint` | targets Android, `iosArm64`, `iosSimulatorArm64`; SDK and Java levels; test defaults (BUILD-15); lint (BUILD-25); Spotless; `checkModuleGraph` |
| `{{CONVENTION_PREFIX}}.kmp.compose` | Compose compiler + `org.jetbrains.compose` | common Compose artifacts, `Res` package, resource packaging on Android (BUILD-44) |
| `{{CONVENTION_PREFIX}}.kmp.metro` | `dev.zacsweers.metro` | dependency injection for a module with `@Inject` / `@Contributes…` types |
| `{{CONVENTION_PREFIX}}.kmp.shared` | `.kmp.library` + `.kmp.compose` + `.kmp.metro` | `:shared` only: the iOS framework, `explicitApi()` (KMP-07), `generateIosVersionConfig` (BUILD-17) |
| `{{CONVENTION_PREFIX}}.feature.api` | `.kmp.library` | `api(:feature-api)` — a feature's contract module (MOD-09) |
| `{{CONVENTION_PREFIX}}.feature.ui` | `.kmp.library` + `.kmp.compose` + `.kmp.metro` | `:lib-ui`, navigation-compose, lifecycle, `metrox-viewmodel-compose`, test `:core-testing` |
| `{{CONVENTION_PREFIX}}.feature.domain` | `.kmp.library` + `.kmp.metro` | `:lib-common`, test `:core-testing` |

`com.android.kotlin.multiplatform.library` builds **one variant**: a shared module has no build types, no flavors and
no `BuildConfig`. Its Android settings live in `kotlin { android { } }`, its host tests exist only on request
(BUILD-15), its Android resources are off by default (BUILD-44) and its Android code is linted only with
`com.android.lint` applied (BUILD-48); the conventions take care of all three. A dependency is declared per source set
(`commonMain`, `androidMain`, `iosMain`, `commonTest`).
The three `feature.*` conventions compose the platform ones and add what every module of that role needs, so a
feature module's build file is its plugin, its namespace and its own edges (`:x-ui → :x-ui-api, :x`, infra it
uses). They reference the kernel modules (`:feature-api`, `:lib-ui`, `:lib-common`, `:core-testing`) only when
a module applies them, so `build-logic` builds before those modules exist.
*Why:* three opt-ins of the Android plugin fail silently when forgotten (tests that never run, resources missing at
runtime, code never linted), so they belong in one place. Without role conventions, every scaffolded feature copies
the same plugin set and baseline edges, and a change to them means editing N features by hand.

**BUILD-04** — A module build file is declarative: `plugins { alias(libs.plugins.{{CONVENTION_PREFIX}}.…) }`, the namespace, and
dependencies per source set. It MUST NOT set anything a convention owns (targets, `compileSdk`, `minSdk`, Java version,
Compose artifacts, the Metro plugin, test defaults, the framework).
```kotlin
plugins {
    alias(libs.plugins.{{CONVENTION_PREFIX}}.feature.ui)   // feature modules: the role convention only
}

kotlin {
    android { namespace = "{{ROOT_PACKAGE}}.orders.ui" }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":orders-ui-api"))
            implementation(project(":orders"))
        }
    }
}
```
A shared module that is not a feature module combines the platform conventions (`.kmp.library`, then `.kmp.compose`,
then `.kmp.metro`).
*Why:* duplicated settings diverge silently: one module on a different Java target, or without one of the iOS targets,
breaks its consumers and not itself.

**BUILD-05** — `.kmp.compose` and `.kmp.metro` configure source sets created by `.kmp.library`, and
`.android.application.compose` configures the extension created by `.android.application`, so they MUST be listed
**after** their base convention in `plugins {}`; applied alone they fail fast with a message naming the missing one.
*Why:* the lookup by type or name fails with an obscure error if the base plugin is missing.

**BUILD-06** — Platform levels live in one `object ProjectConfig` in `build-logic` (`COMPILE_SDK`, `TARGET_SDK`,
`MIN_SDK`, `IOS_DEPLOYMENT_TARGET`, `JVM_TARGET`), each with a comment saying what forces its value. The Xcode project
takes the deployment target from the generated `Version.xcconfig` (BUILD-17) and MUST NOT set its own.
*Why:* `compileSdk` is often forced by a library (see `toolchain.md`); the comment stops a "cleanup" from
lowering it. A deployment target typed into Xcode drifts from the one the shared code is built for.

**BUILD-07** — Inside convention code the catalog is reached through an **`internal`**
`val Project.libs: VersionCatalog` extension with string lookups (`libs.findLibrary("compose-runtime").get()`).
*Why:* a public extension leaks onto every module's build-script classpath and shadows Gradle's generated
type-safe `libs` accessor (breaks `libs.androidx.*` everywhere).

**BUILD-08** — Convention classes live in the default package of `build-logic/convention`, are named
`<Family><Thing>ConventionPlugin` (`Android…`, `Kmp…`, `Feature…`), and share helpers as `internal fun Project.configureX(…)`.
*Why:* a predictable shape lets an agent add a convention by analogy.

**BUILD-09** — Adding a convention: add the class, register it in `gradlePlugin { plugins { register(…) } }`
with id `{{CONVENTION_PREFIX}}.kmp.<name>` (shared modules), `{{CONVENTION_PREFIX}}.android.<name>` (the Android app) or `{{CONVENTION_PREFIX}}.feature.<role>`
(a module-role convention that composes platform ones), add a catalog plugin marker
`{{CONVENTION_PREFIX}}-kmp-<name> = { id = "{{CONVENTION_PREFIX}}.kmp.<name>", version = "unspecified" }`
(`-android-<name>`, `-feature-<role>` likewise), then update this table and the architecture skill in the same change.
A convention id is never removed or repurposed: build files written against it keep working after an upgrade.
*Why:* the `unspecified` marker is how a module applies an included-build plugin through `libs.plugins.*`.

## 3. Version catalog

**BUILD-10** — Every external version MUST be declared in `gradle/libs.versions.toml` and referenced as
`libs.*`; no inline version anywhere in a build file. The one tolerated exception is a plugin in the
`settings.gradle.kts` `plugins {}` block (e.g. the JDK toolchain resolver), where the catalog is not yet
available — it carries a comment saying so.
*Why:* one place to upgrade, one place to audit; inline versions are how two copies of a library end up on the
classpath.

**BUILD-11** — `[libraries]` are grouped under comment headers by concern (build-logic classpath, DI and
coroutines, Compose, network, test-only, and one header per Recommended component that adds entries). A version
that is pinned below latest for a reason carries that reason as a comment **directly above** it, including what
must change before it can move.
*Why:* a pin without a reason gets "upgraded" by the next agent and breaks the build in a way that takes hours
to trace back.

**BUILD-12** — The catalog MUST NOT declare plugins that must never be applied (notably the standalone Kotlin
Android plugin and `com.android.library`, BUILD-30) and SHOULD NOT keep unused entries.
*Why:* a declared alias is an invitation; unused entries rot and mislead upgrades.

## 4. Root files

**BUILD-13** — Root files:
- `settings.gradle.kts`: `repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)`; `google()` restricted
  with `content { includeGroupByRegex(…) }` to Android/Google/AndroidX groups in `pluginManagement`.
- root `build.gradle.kts`: **every** plugin alias any module applies is declared `apply false` (Android
  application, Android multiplatform library, Android lint, Kotlin Multiplatform, Compose compiler, Compose
  Multiplatform, Kotlin serialization, Metro, Spotless), with a comment that this puts them on the shared classpath for
  the conventions.
- `gradle.properties`: `org.gradle.configuration-cache=true`, `kotlin.code.style=official` and JVM
  args, each with a comment saying why.
- `.gitignore`: standard Android entries plus `keystore.properties`, `*.jks`, `*.keystore`; every module and
  `build-logic` has its own `.gitignore` with `/build`.
*Why:* modules declaring repositories make resolution order non-deterministic; a plugin applied by alias but not
declared at the root loads in a separate classloader and can break type sharing between plugins.

**BUILD-14** — The configuration cache MUST stay on, so build scripts and conventions MUST read files only through
`providers` (`providers.fileContents(layout.projectDirectory.file("…")).asText`) and Gradle properties through
`providers.gradleProperty(…)`; never `File(...).readText()` at configuration time.
*Why:* a direct read is not tracked — a CI job that rewrites `version.properties` and then builds would reuse a
cached configuration and bake the old version into the artifact.

## 5. Test defaults in conventions

**BUILD-15** — The `.kmp.library` and `.android.application` conventions MUST own test defaults:

| Tests | Source set | Task | Needs |
|---|---|---|---|
| shared, on the JVM | `commonTest` (plus `androidHostTest` for Android code) | `testAndroidHostTest` | nothing |
| shared, on iOS | `commonTest` (plus `iosTest` for iOS code) | `iosSimulatorArm64Test` | a Mac with Xcode and a simulator |
| the Android app | `androidApp/src/test` | `:androidApp:testDebugUnitTest` | nothing |

Every shared module gets `withHostTest { isReturnDefaultValues = true }` and, in `commonTest`, kotlin-test,
kotlinx-coroutines-test and Turbine (the shared `:core-testing` module comes with the `feature.*` conventions, see
`70-testing.md`). A test goes into `commonTest` unless it tests platform code.
*Why:* the multiplatform Android plugin has **no** host tests unless they are requested: `commonTest` would still
compile, and simply never run on the JVM. `isReturnDefaultValues` is needed because Android code that logs calls
`android.util.Log`, which throws "not mocked" on the stubbed `android.jar`.

**BUILD-16** — Kotlin compiler options, when needed, are set only with the `kotlin { compilerOptions { } }` DSL
inside a convention, never per module.
*Why:* the legacy `kotlinOptions {}` DSL is gone under built-in Kotlin (BUILD-30), and per-module flags diverge.

## 6. Versioning

**BUILD-17** — `version.properties` at the repo root holds exactly one line `VERSION_NAME=MAJOR.MINOR.PATCH`
(three integers). It is the single source of the version **of both apps**. With a CI bot it is owned by CI: a release job
bumps and commits it. Without one (`ci-cd` bot mode `none`) it changes only through a reviewed PR, and the build numbers
come from `-PversionCodeOverride` / `-PiosBuildNumberOverride` (BUILD-18). `AppVersion` in `build-logic` parses it
through `providers.fileContents` (BUILD-14), fails the build with a clear message if the line is missing, malformed or
out of range, and is unit-tested. It feeds:
- Android: the application convention sets `versionName` and `versionCode`;
- iOS: `./gradlew generateIosVersionConfig` writes `iosApp/Configuration/Version.xcconfig` (gitignored) with
  `MARKETING_VERSION`, `CURRENT_PROJECT_VERSION`, `APP_VERSION_LABEL` and `IPHONEOS_DEPLOYMENT_TARGET`. Xcode reads
  build settings **before** it runs build phases, so the task MUST run before `xcodebuild`, not from a build phase.
*Why:* a version typed into a build file or into Xcode is bumped by hand and forgotten, and two apps with their own
version drift apart; a CI-owned file makes the released version reproducible from the tag.

**BUILD-18** — The build number is **derived**, never stored:
```kotlin
// capacities: major, minor <= 99; patch <= 999; the trailing digit is reserved (hotfix rebuilds)
val code = (major * 100_000 + minor * 1_000 + patch) * 10
```
It is the default of Android's `versionCode` and of iOS's `CFBundleVersion`. Each platform has its **own** override:
`-PversionCodeOverride=<int>` for Android (CI passes the commit count there when no bot pushes version bumps, `ci-cd`
bot mode `none`), `-PiosBuildNumberOverride=<int>` for iOS. An override that is not a positive integer fails the build.
*Why:* a derived code is monotonic whenever the version name grows, so the store never rejects an upload for
a stale code, and nobody has to remember to bump two numbers. App Store Connect also wants a higher build number for
every new upload of the **same** version, which Android's number should not be dragged along with.

**BUILD-19** — Every build that is not the release pipeline is visibly a test build; the release pipeline passes
`-PreleaseBuild=true`. On Android the marker is a `-test` suffix on `versionName`. On iOS `CFBundleShortVersionString`
MUST stay `MAJOR.MINOR.PATCH`, so the marked text goes into the separate `APP_VERSION_LABEL` setting, which the About
screen shows.
*Why:* a tester can tell from the About screen whether a build came from the release pipeline. An iOS version string
accepts integers and dots only: a suffix is rejected at upload.

## 7. Signing

**BUILD-20** — Signing values resolve per key in this order: local `keystore.properties` (gitignored, parsed via
`providers.fileContents`, `#` and blank lines skipped) → environment variable.

| Property | Env var |
|---|---|
| `storeFile` (default `{{KEYSTORE_FILE}}` at the repo root) | `KEYSTORE_FILE` |
| `keystorePassword` | `KEYSTORE_PASSWORD` |
| `keyAlias` | `KEY_ALIAS` |
| `keyPassword` | `KEY_PASSWORD` |

A committed `keystore.properties.template` documents the keys.
*Why:* developers sign locally from a file, CI from secrets, and the build script has one code path for both.

**BUILD-21** — When all four values are present, **both** `debug` and `release` are signed with that key; when
any is missing, `release` falls back to the debug key so keyless builds (fresh clone, PR CI) still succeed. A
keystore or `keystore.properties` MUST NEVER be committed; the installer never creates keys.
*Why:* identical signatures let an IDE-installed build update over a CI artifact without uninstalling (and losing
data); the keyless fallback keeps the build green before signing is set up (a deferred `ci.signing` item).

## 8. Release optimization (R8)

**BUILD-22** — Whether release builds run R8 (shrinking/obfuscation/optimization) MUST be an explicit,
recorded decision (an ADR in the target project), not a template default nobody looked at. The shipped default
is **disabled**, with the reason in a comment next to the setting:
- enabling requires keep rules for reflection-based code (kotlinx-serialization serializers, Retrofit service
  interfaces are covered by their libraries; project DTOs and anything looked up
  by name are not), placed in the keep-rule location the AGP version expects (`toolchain.md`);
- code MUST NOT use an object's runtime class (`x::class`, `simpleName`) as a key or an identity: R8 merges small classes of
  the same shape. In a log line it is fine;
- enabling requires a release smoke test on a device before the first release, because R8 failures surface at
  runtime, not at build time.
*Why:* R8 silently breaks reflection and class identity at runtime; leaving it "whatever the template had" means either an
unshrunk APK nobody chose or a crash nobody tested.

**BUILD-23** — Product flavors are not used by default, and shared modules cannot have them (nor build types or
`BuildConfig`, BUILD-03). "Is this a debug build" comes from the app as `AppBuild`, a value each app passes to the graph; what depends on
it (base URLs) is bound by the host in one place (MOD-15). A project that adds flavors adds them to `:androidApp` and keeps the single
injection point; the iOS counterpart is an Xcode configuration.
*Why:* flavors multiply every Gradle task and CI cost; one injection point keeps the switch to flavors a local
change, and it is the only mechanism that works the same on both platforms.

## 9. Module graph check

**BUILD-24** — The `.kmp.library` and `.android.application` conventions MUST register a `checkModuleGraph` task on
every module and hook it into `check`. It classifies modules by their MOD-20 names (Android host `:androidApp`, shared
host `:shared`, kernel, test kit, feature contract /
UI / domain, infra) and fails on any project edge, declared in any source set, that breaks MOD-01
(nothing → `:androidApp`; only `:androidApp` → `:shared`; kernel → only a
lower kernel module; domain → UI; infra → feature), MOD-07 (`:core-testing` outside test configurations),
MOD-09 (contract → anything but `:feature-api`), MOD-10 (domain → `:lib-ui`), MOD-11 (feature → another
feature's trio), MOD-19 (domain → sibling domain) or KMP-03 (Compose, or an edge towards it, in `:network`, `:auth` or `:connectivity`). Each failure names the rule:
`MOD-11: :orders-ui depends on :home (commonMainImplementation) (feature → another feature). Use a host seam (MOD-18).`
The rules live in a pure `ModuleGraphRules` object with JVM unit tests in `build-logic`
(`./gradlew :build-logic:convention:test`); the task only collects edges, as strings, at configuration time
(BUILD-14). The `foundation` and `architecture` gates and the PR pipeline run `checkModuleGraph`. See ADR-0012.
*Why:* the dependency direction is the load-bearing rule of the architecture, and agents break prose rules; they
cannot ignore a red build. Naming-based classification needs no per-module configuration and follows the same
rule an agent reads.

## 10. Lint and formatting

**BUILD-25** — The `.kmp.library` and `.android.application` conventions MUST own the Android Lint configuration
(`configureAndroidLint`): `abortOnError = true`, XML and SARIF reports, and a short list of disabled checks whose
result depends on the day the build runs rather than on the code (`GradleDependency`, `NewerVersionAvailable`,
`AndroidGradlePluginVersion`) or contradicts a recorded decision (`OldTargetApi`, BUILD-35), each with its reason in
the code. Lint covers **Android code**: `:androidApp` and what a shared module compiles for Android. It says nothing about
`iosMain`, where ktlint (BUILD-26) and the compiler are the only gates. `:androidApp` sets `checkDependencies = true`,
so `./gradlew :androidApp:lintDebug` checks every module in one run (shared modules only with the plugin of BUILD-48),
and `baseline = file("lint-baseline.xml")`. The installer renders that baseline **empty**; the payload passes lint with
no findings. A finding is fixed, or suppressed at the line with `@SuppressLint` / `tools:ignore` plus a comment
saying why; it MUST NOT be added to the baseline to get green. The baseline exists for findings a project already
had when it adopted the rule (regenerated once with `./gradlew :androidApp:updateLintBaseline`, reviewed as a change).
Extra Compose rules (`compose-lints`) are a catalog entry only; a project opts in with `lintChecks(libs.compose.lints)`.
*Why:* lint catches permission, API-level and Compose misuse that unit tests do not, but only if it runs on every
change; a baseline that absorbs new findings turns it off silently, and a time-dependent finding trains everyone
to ignore red.

**BUILD-26** — Kotlin sources of every source set (`src/**/*.kt`) and module build scripts (`*.gradle.kts`) MUST be formatted by ktlint
through Spotless, configured by the `.kmp.library` and `.android.application` conventions (`configureSpotless`) and the root
`.editorconfig`, which the IDE reads too. `spotlessCheck` runs as part of `check`; `./gradlew spotlessApply` fixes
what it reports. The Spotless and ktlint versions are catalog entries; a ktlint upgrade is its own change followed
by one `spotlessApply`. `.editorconfig` disables only rules that cannot hold for template-generated code: import
ordering (the correct order depends on the root package chosen at install) and signature joining (decided by
line length, which depends on installed names). `max_line_length` leaves a margin above the payload's own width
for the same reason. The root build scripts and `build-logic` are outside the check (root `build.gradle.kts` stays
`apply false` only, BUILD-13).
*Why:* agent-written code drifts in style between sessions; a formatter in the build makes the style a property
of the repository instead of the author, and keeps review diffs about behaviour.
