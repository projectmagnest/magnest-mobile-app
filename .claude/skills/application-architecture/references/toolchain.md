# Toolchain — upgrades and version-conditional gotchas (component: foundation)

The versions themselves live only in `gradle/libs.versions.toml` (with a pin reason above every held-back
entry); the spec's last known-good set is in `.arch-spec/spec/specs/toolchain.md`. Every gotcha below is
written version-conditionally so it visibly stops applying after an upgrade. BUILD-30 (never apply the
standalone Kotlin Android plugin on AGP with built-in Kotlin) is a golden rule in `SKILL.md`.

Contents: 1. Coupled groups · 2. Upgrading safely · 3. Gotchas · 4. Diagnosing a red build

---

## 1. Coupled groups

Move these together, never one member alone:

| Group | Why coupled |
|---|---|
| Kotlin + Compose compiler plugin + serialization plugin + Metro | share or follow the Kotlin version (BUILD-46) |
| Kotlin → Gradle and AGP | Kotlin's Gradle plugin documents the supported range of both (BUILD-45) |
| Compose Multiplatform + its Material 3 + Coil + `compileSdk` | one newer member raises Compose for the whole graph (BUILD-47) |
| AndroidX and JetBrains libraries + `compileSdk` | some releases require a higher compile SDK (BUILD-35) |
| Kotlin + libraries built with a newer Kotlin | may be unreadable, on Android or on iOS (BUILD-39) |

## 2. Upgrading safely

1. Branch; record the command of step 3 green on the current set.
2. Move one coupled group at a time, in this order, building and testing after each: Kotlin group with Metro →
   Gradle wrapper (run `./gradlew wrapper --gradle-version <v>` twice so the wrapper jar updates too) and AGP, inside
   Kotlin's range → Compose group → AndroidX (check the minimum compile SDK) → everything else.
3. After each group: `./gradlew --stop`, then `./gradlew clean :androidApp:assembleDebug testAndroidHostTest
   :androidApp:lintDebug compileKotlinIosArm64 compileKotlinIosSimulatorArm64`.
4. Re-read every gotcha below; strike the ones the upgrade invalidated with an override or a removal note
   (skills-maintenance, amend) and update the pin comments in the catalog in the same change.

## 3. Gotchas

**BUILD-31** — On AGP with the parameterless `CommonExtension`, convention code for `:androidApp` takes
`commonExtension: CommonExtension` and uses property access (`defaultConfig.apply { }`,
`buildFeatures.compose = true`), not the older lambda DSL. Shared modules have no `CommonExtension`: configure
`KotlinMultiplatformAndroidLibraryTarget` inside `kotlin { }`. *Why:* convention code copied from older references does
not compile against that API.
<!-- origin: arch-spec BUILD-31 -->

~~BUILD-32~~ (removed in v0.3: KSP only; the build has no KSP)
<!-- origin: arch-spec BUILD-32 -->

~~BUILD-33~~ (removed in v0.3: KSP only; the build has no KSP)
<!-- origin: arch-spec BUILD-33 -->

~~BUILD-34~~ (removed in v0.3: Hilt only; Metro replaces Hilt)
<!-- origin: arch-spec BUILD-34 -->

**BUILD-35** — An AndroidX release may require a `compileSdk` above `targetSdk`; that is fine. ProjectConfig's
compile SDK comment names the library that forces it, and the machine needs that SDK platform installed.
*Why:* compile and target SDK are independent — raising the target changes runtime behaviour and is a
deliberate decision; raising the compile SDK is not.
<!-- origin: arch-spec BUILD-35 -->

**BUILD-36** — The convention-side `Project.libs` accessor stays `internal` (BUILD-07). *Why:* a public
extension named `libs` on the build-logic classpath shadows the generated type-safe accessor in every module.
<!-- origin: arch-spec BUILD-36 -->

~~BUILD-37~~ (removed in v0.3: a KSP limit; the build has no KSP)
<!-- origin: arch-spec BUILD-37 -->

**BUILD-38** — Never write slash-star inside a KDoc or block comment (a path glob like `/v1/items/...` is
fine; with a star it is not). Kotlin block comments nest, so the comment swallows the rest of the file.
*Why:* the compiler then reports unresolved names or missing bindings in other files; the only direct tell is
"Unclosed comment" on the file's last line.
<!-- origin: arch-spec BUILD-38 -->

**BUILD-39** — A library built with a newer Kotlin can be unreadable by the project's compiler: "incompatible metadata
version" on Android, a klib compatibility error on iOS. Compile for both before accepting an upgrade; otherwise pin it
in the catalog with a comment and move it with Kotlin. *Why:* the error names the library, not the Kotlin version that
is the real constraint.
<!-- origin: arch-spec BUILD-39 -->

~~BUILD-40~~ (removed in v0.3: Hilt only; Metro generates no Java)
<!-- origin: arch-spec BUILD-40 -->

**BUILD-41** — Configuration-cache-safe reads only: `providers.fileContents`, `providers.gradleProperty`,
`providers.environmentVariable` (BUILD-14). *Why:* untracked inputs make cached configurations stale without
any error.
<!-- origin: arch-spec BUILD-41 -->

~~BUILD-42~~ (removed in v0.3: Hilt only; `metroViewModel()` replaces `hiltViewModel()`)
<!-- origin: arch-spec BUILD-42 -->

**BUILD-43** — On AGP with the `optimization { enable = … }` DSL, R8 is switched there (not with
`isMinifyEnabled`) and keep rules live where that AGP version reads them (`androidApp/src/main/keepRules/` here);
re-check both on every AGP upgrade (BUILD-22). *Why:* rules in a location AGP no longer reads are silently
ignored.
<!-- origin: arch-spec BUILD-43 -->

**BUILD-44** — Shared modules use Compose resources: files in `src/commonMain/composeResources/`, read through
`io.projectmagnest.<module without dashes>.resources.Res`, which stays `internal`. `R` is only for what Android itself
reads (manifest, themes, launcher icon). The convention switches on `androidResources.enable`. *Why:* `R` does not exist
on iOS; without that flag the build is green, the resources are missing from the APK and the first read crashes.
<!-- origin: arch-spec BUILD-44 -->

**BUILD-45** — Keep Gradle and AGP inside the range that Kotlin's Gradle plugin documents, even when newer stable releases
exist. *Why:* outside it a build may work and still break in one task or target.
<!-- origin: arch-spec BUILD-45 -->

**BUILD-46** — Each Metro release supports a range of Kotlin versions: check its compatibility table and move both in one
commit. *Why:* a compiler plugin uses compiler internals; a mismatch crashes the compiler.
<!-- origin: arch-spec BUILD-46 -->

**BUILD-47** — Compose Multiplatform from the release named in the catalog comment on needs a minor SDK platform that is
installed separately. Install it first, then move `compileSdk`, Compose, Material 3 and Coil in one commit. *Why:* one
library that pulls in the newer Compose raises it everywhere, and unrelated modules fail.
<!-- origin: arch-spec BUILD-47 -->

**BUILD-48** — Shared modules need `com.android.lint` (the `.kmp.library` convention applies it). *Why:* without it
`:androidApp:lintDebug` skips `androidMain` and stays green over real findings.
<!-- origin: arch-spec BUILD-48 -->

## 4. Diagnosing a red build

| Symptom | Usual cause |
|---|---|
| unresolved names in files nobody touched | BUILD-38 (slash-star in a comment) |
| Android green, iOS compile red | a platform import in `commonMain` (KMP-01), or a library without that iOS target |
| `[Metro/MissingBinding]` | no binding for that type on **this** platform: the implementation in `androidMain` or `iosMain` lacks its `@Contributes…` annotation, or its module lacks the `.kmp.metro` convention |
| `kotlinOptions` unresolved, "Kotlin plugin is not needed" | built-in Kotlin (BUILD-30) |
| `xcrun` fails while linking or testing iOS | full Xcode is missing; the iOS compile works without it (KMP-02) |
| resource missing at runtime, build green | BUILD-44 |
| "incompatible metadata version" | BUILD-39 |
| version unchanged after editing `version.properties` | a non-`providers` read (BUILD-14) |
| compile SDK platform missing | install the platform named in ProjectConfig (BUILD-35) |
