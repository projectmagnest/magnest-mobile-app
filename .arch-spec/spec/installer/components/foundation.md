# Component: foundation (Core)

Rules: `specs/20-build-system.md` (BUILD-*), `specs/25-multiplatform.md` (KMP-*) and `specs/toolchain.md` (known-good set + version-conditional
gotchas). Shorthands as in `INSTALL.md`: `SPEC=.arch-spec/spec`, `R` = `python3 $SPEC/installer/render.py --target .`

## Starting point

The installer works on Android Studio's Empty Activity project. That template puts the app in `app/`; `R init` renames
the folder to **`androidApp/`** and changes `include(":app")` to `include(":androidApp")` in `settings.gradle.kts` (MOD-20)
and reports it as `renamed_app_to_androidApp`. It does so only when `androidApp/` does not exist and `settings.gradle.kts` has
that one plain include; otherwise it stops with an error or leaves the project alone. Android Studio needs a Gradle sync
afterwards, and an existing run configuration for `app` has to be selected again.

## What it adds

The build system every other component builds on. It replaces the stock Gradle files of the empty project; it
does **not** touch any Kotlin source, so the stock `MainActivity` and `ui/theme` keep compiling until
`architecture` replaces them. If `APP_PACKAGE` differs from the stock namespace, the foundation-only commit
**compiles but would not launch**: the manifest's `.MainActivity` resolves against the new namespace. That is
expected, because `architecture` follows in the same install. Don't hand out an APK from that commit.

| File | Purpose |
|---|---|
| `settings.gradle.kts` | `includeBuild("build-logic")`, repositories (`FAIL_ON_PROJECT_REPOS`), foojay toolchain resolver, `rootProject.name = "{{PROJECT_SLUG}}"`, the `// <arch-spec:includes>` marker block; includes `:androidApp` and `:shared` |
| `build.gradle.kts` | every plugin `apply false` (shared classpath for the convention plugins) |
| `gradle.properties` | configuration cache ON |
| `gradle/libs.versions.toml` | the known-good catalog: Core libraries + test kit + convention-plugin aliases; Recommended components append their own blocks. **No** `kotlin-android` alias |
| `gradle/gradle-daemon-jvm.properties`, `gradle/wrapper/gradle-wrapper.properties` | pinned daemon JVM and Gradle version of the known-good set |
| `build-logic/` | composite build: `ProjectConfig` (SDK levels, iOS deployment target, Java level), `AppVersion` (one version for both apps), `internal Project.libs`, the conventions `{{CONVENTION_PREFIX}}.android.application`, `.android.application.compose`, `.kmp.library`, `.kmp.compose`, `.kmp.metro`, `.kmp.shared` and the feature roles `{{CONVENTION_PREFIX}}.feature.api` / `.feature.ui` / `.feature.domain`. They carry the targets, test defaults (BUILD-15), Android Lint (BUILD-25, BUILD-48), ktlint through Spotless (BUILD-26) and `checkModuleGraph` (BUILD-24); rules and version parsing are unit-tested in `build-logic/convention/src/test` |
| `.editorconfig` | formatting rules shared by the IDE and ktlint (BUILD-26) |
| `androidApp/lint-baseline.xml` | the Android Lint baseline, rendered **empty** (BUILD-25) |
| `androidApp/build.gradle.kts` | conventions applied; depends on `:shared`; signing chain; `optimization { enable = false }` with the reason; the `// <arch-spec:app-dependencies>` marker block |
| `shared/build.gradle.kts` | the shared host and the one iOS framework (KMP-07). It has no source yet: `architecture` brings the app |
| `androidApp/src/main/keepRules/rules.keep` | the keep-rule location for when R8 is enabled |
| `version.properties` | `VERSION_NAME=0.1.0` — single source of the version of both apps |
| `keystore.properties.template` | how to sign locally; the real `keystore.properties` and `{{KEYSTORE_FILE}}` are gitignored |
| `.gitignore` | stock entries + keystore/credentials, Xcode user data, the generated `iosApp/Configuration/Version.xcconfig`; `.arch-spec/` is deliberately **not** ignored |

It does **not** create the Xcode project in `iosApp/`; `generateIosVersionConfig` already writes the version file it will
read.

It **removes** the stock `androidApp/proguard-rules.pro` (keep rules now live in `androidApp/src/main/keepRules/`). If the user
had put rules in it, move them into `rules.keep` before deleting.

Versioning and signing behaviour of `androidApp/build.gradle.kts` and its convention:
- `versionName` = `VERSION_NAME`, plus `-test` unless the build passes `-PreleaseBuild=true`;
- `versionCode` = `MMmmmPPP0` derived from `VERSION_NAME` (e.g. `1.2.95` → `1020950`), or `-PversionCodeOverride=<int>`
  when a pipeline supplies one;
- iOS gets the same version without a suffix, plus `APP_VERSION_LABEL` with it (BUILD-19) and its own
  `-PiosBuildNumberOverride=<int>`;
- signing values come from `keystore.properties`, then env vars `KEYSTORE_FILE` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` /
  `KEY_PASSWORD`; with all four present debug **and** release use that key, otherwise release falls back to the
  debug key (keyless builds still succeed).

## Prerequisites

- A stock Android Studio "Empty Activity" (Compose, Kotlin DSL, version catalog) project, `R init` done.
- JDK 17+ to launch Gradle (the daemon itself runs on the JVM pinned in `gradle-daemon-jvm.properties`;
  Gradle provisions it through foojay on first use, which needs network once).
- Android SDK platform `COMPILE_SDK` installed (`sdkmanager "platforms;android-<COMPILE_SDK>"`).
- For iOS nothing to install: the gate needs no Xcode, and Gradle downloads the Kotlin/Native toolchain into `~/.konan` on
  first use. Linking the framework, simulator tests and the iOS app need a Mac with full Xcode.

## Questions (all skippable)

| Parameter | Ask | Safe placeholder / derivation |
|---|---|---|
| `PROJECT_SLUG` | "Short kebab-case project id?" | `APP_NAME` in kebab-case |
| `APPLICATION_ID` | "Application id for the store?" | from the stock `applicationId` |
| `APP_PACKAGE` | "Kotlin namespace of `:androidApp`?" | = `APPLICATION_ID` |
| `ROOT_PACKAGE` | "Package root for the modules?" | `APP_PACKAGE` minus its last segment |
| `CONVENTION_PREFIX` | rarely asked | last segment of `ROOT_PACKAGE` |
| `MIN_SDK` | "Lowest Android version (API level)?" | stock `minSdk`, else 24 |
| `TARGET_SDK`, `COMPILE_SDK`, `IOS_DEPLOYMENT_TARGET`, `JVM_TARGET` | not asked — known-good set | `specs/toolchain.md` |
| `KEYSTORE_FILE` | not asked during a fresh install unless `ci-cd` is selected; "Release keystore file name at the repo root?" | `{{PROJECT_SLUG}}-release.jks` (deferred `ci.signing`) |

Record with `R set KEY=VALUE …` (`KEY=-` = skipped).

## Install

```
R plan foundation       # expect: the stock Gradle files listed as replaced, androidApp/proguard-rules.pro removed
R install foundation
```

No manual edits. Review the diff of `androidApp/build.gradle.kts` against the stock one with the user only if they had
customised it (not the case in a fresh project).

## Gate

```
./gradlew help
./gradlew :build-logic:convention:test
./gradlew :androidApp:assembleDebug checkModuleGraph
./gradlew :shared:compileKotlinIosArm64 :shared:compileKotlinIosSimulatorArm64
```

Show the command and the tail (`BUILD SUCCESSFUL`). The stock app still builds at this point. `spotlessCheck` and
`:androidApp:lintDebug` are not part of this gate: the stock Android Studio sources are not ktlint-formatted, and with a
non-stock `APP_PACKAGE` lint rightly reports the manifest's `.MainActivity` as missing (see above).
`architecture`, installed next, replaces those sources; its gate runs both.

**Not a fresh project** (the module already has its own code): run `./gradlew spotlessApply` once and commit that
reformat on its own, before any other change, so later diffs carry no formatting noise. If `:androidApp:lintDebug` reports
findings in existing code, show them to the user; with their agreement, record them once with
`./gradlew :androidApp:updateLintBaseline` (its own commit) — never for findings in code the installer rendered.

## Completing deferred items

- **`ci.signing`** (`KEYSTORE_FILE`): `R set KEYSTORE_FILE=<name>.jks`, `R rerender KEYSTORE_FILE` (updates
  `.gitignore`, the template and `androidApp/build.gradle.kts` if unmodified). The user then places the keystore at the
  repo root and creates `keystore.properties` from the template — never commit either, never generate a keystore
  for them.
- **Enabling R8** is not a deferred item but a recorded decision (BUILD-22): `optimization { enable = true }` in
  `androidApp/build.gradle.kts`, keep rules in `androidApp/src/main/keepRules/rules.keep`, then `./gradlew :androidApp:assembleRelease`
  and a smoke test of the release APK on a device.

## Troubleshooting

| Symptom | Cause → fix |
|---|---|
| `Plugin [id: 'org.jetbrains.kotlin.android'] …` / "Kotlin plugin is not needed" | AGP ≥ 9 has built-in Kotlin in `:androidApp`. Remove any `kotlin-android` alias or `kotlin("android")` (BUILD-12, BUILD-30). |
| Android builds, the iOS compile fails on an unresolved `java.*` / `android.*` name | a platform import in `commonMain` (KMP-01). |
| `libs.androidx.*` unresolved in a module build file | something declared a public `Project.libs`; it must stay `internal` in build-logic. |
| `CommonExtension` type-argument / `defaultConfig { }` errors in build-logic | AGP ≥ 9 `CommonExtension` has no type parameters; use property access (`defaultConfig.apply { }`). |
| `[Metro/MissingBinding]` on one platform only | the implementation in `androidMain` or `iosMain` lacks its `@Contributes…` annotation (KMP-01). |
| `xcrun` exits with an error in a `link…` or `ios…Test` task | full Xcode is missing; these tasks need it, the gate does not (KMP-02). |
| AAR metadata error asking for a `compileSdk` minor level | something pulled in a newer Compose Multiplatform (BUILD-47). |
| `compileSdk` error from an androidx artifact ("requires compileSdk N") | raise `COMPILE_SDK` (`R set COMPILE_SDK=N`, `R rerender COMPILE_SDK`), keep `TARGET_SDK`. |
| "Cannot find a Java installation … matching languageVersion=21" offline | the daemon JVM is provisioned through foojay; run once online or install that JDK locally. |
| Configuration-cache problem mentioning a file read | a build script read a file with `java.io`; use `providers.fileContents(...)`. |
| `spotlessKotlinCheck` / `spotlessKotlinGradleCheck` fails | `./gradlew spotlessApply`, review, commit. Never disable a ktlint rule to get green; `.editorconfig` changes are a reviewed decision (BUILD-26). |
| `:androidApp:lintDebug` "Aborting build since new baseline file was created" | `androidApp/lint-baseline.xml` was deleted; restore it (`R status` shows it as modified/deleted) instead of letting lint regenerate it. |
| `checkModuleGraph` fails with `MOD-…` | an illegal project edge (BUILD-24); fix the dependency (host seam, port, or move the code to the host), never the rule. |
| Platform `android-<COMPILE_SDK>` missing | install it with `sdkmanager`, or (user's choice, recorded) set `COMPILE_SDK` to the newest installed platform ≥ what the catalog's libraries require. |

## Commit message

`chore(arch-spec): foundation [spec vX.Y.Z]`
