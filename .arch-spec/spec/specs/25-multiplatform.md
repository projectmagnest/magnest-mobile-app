# 25 — Multiplatform: shared code, two platforms, one framework (KMP)

Tier: **Core** (component `foundation`). Rules use RFC 2119 wording. How the build implements them is in
`20-build-system.md`; version-conditional gotchas are in `toolchain.md`. Placeholders: `{{ROOT_PACKAGE}}`,
`{{APP_PACKAGE}}`.

KMP-06 is reserved for a component that is not ported to Kotlin Multiplatform yet; do not use the number for anything else.

---

## 1. Shape of the project

```
:androidApp (Android app) ──▶ :shared ──▶ features, infra, kernel modules
iosApp (Xcode project)    ──▶ Shared.framework, built from :shared
```

| Part | Holds |
|---|---|
| feature, infra and kernel modules | the app: logic and Compose UI in `commonMain`, platform implementations in `androidMain` / `iosMain` |
| `:shared` | the wiring: dependency graph, navigation, host chrome, and the framework for iOS |
| `:androidApp` | the Android entry point, manifest, signing, build types, debug-only modules |
| `iosApp` | the Xcode project: the iOS entry point, `Info.plist`, signing |

Targets of every shared module: Android, `iosArm64` (devices), `iosSimulatorArm64` (simulator on Apple silicon). The
conventions declare them (BUILD-03); a module MUST NOT add or drop one.

## 2. Common code

**KMP-01** — `commonMain` and `commonTest` MUST NOT import a platform API (`android.*`, `java.*`, `javax.*`,
`platform.*`, or an Android-only library). A platform feature sits behind an **interface in `commonMain`**, with one
implementation in `androidMain` and one in `iosMain`, each bound to the interface in its own source set. The rest of
the code sees the interface only.
```kotlin
// commonMain
interface PlatformInfo { val osName: String }

// androidMain
@ContributesBinding(AppScope::class)
@Inject
class AndroidPlatformInfo : PlatformInfo { … }

// iosMain
@ContributesBinding(AppScope::class)
@Inject
class IosPlatformInfo : PlatformInfo { … }
```
`expect` / `actual` is for the few cases an interface cannot cover (a top-level function or a type without a
dependency graph at hand), each with a comment saying why.
*Why:* an interface can be faked in a test and replaced by the host; an `actual` cannot. The compiler alone does not
hold this rule on Android: with one JVM-based target, `java.util.UUID` in `commonMain` compiles there and fails
only when iOS is compiled (KMP-02). A platform without an implementation fails its build with a missing binding, not
at runtime.

**KMP-02** — Every pull request MUST compile **and** test both platforms:

| Step | Command | Machine |
|---|---|---|
| Android app and shared tests on the JVM | `./gradlew :androidApp:assembleDebug testAndroidHostTest` | any |
| iOS compile of every shared module | `./gradlew compileKotlinIosArm64 compileKotlinIosSimulatorArm64` | a Mac or Linux; no Xcode needed |
| shared tests on iOS | `./gradlew iosSimulatorArm64Test` | a Mac with Xcode |
| the iOS app | `./gradlew generateIosVersionConfig`, then `xcodebuild` for `iosApp` | a Mac with Xcode |

The iOS compile is the local minimum before a commit that touches `commonMain` or `iosMain`. The last two steps MUST run
in CI before an iOS build goes to anyone, also when a developer has no Xcode; while only the Android app ships they MAY be off
(CI-16). A change is not called tested on iOS until they ran.
Linux compiles for iOS only while no module uses cinterop or CocoaPods.
*Why:* a green Android build proves nothing about iOS: forbidden imports, missing iOS bindings and Kotlin/Native
differences show up only there. Found one pull request later, they block somebody else's work.

## 3. Entry points and servers

**KMP-03** — Modules that a second entry point needs MUST work **without the UI**: they use no Compose and depend only on
`:lib-common` and on each other. Today these are `:network`, `:auth` and `:connectivity` (list `HEADLESS` in `ModuleGraphRules`);
`checkModuleGraph` fails on any other project edge and on any Compose library in them. A second entry point is, for example, a
share extension, a widget or a background worker.
*Why:* a share extension on iOS is a separate process with a small memory limit, and it has to read the session and send a
request. Pulling Compose in is one careless import away, compiles, and shows up only as an extension the system kills. The edge
that breaks this may be indirect, so the rule also closes the way through other modules.

**KMP-04** — Data of one server MUST NOT appear under another. When the server address is a runtime value:
- a request belongs to the server that was current when it started. After a switch it is cancelled and its caller gets a
  failure, never a result;
- a token is stored with the id of its server and sent to that server's origin only;
- whatever keeps data of a server (memory, database, image cache) either stores the server's id with the data and compares it on
  read, or is contributed as a `ServerCache` and emptied at the switch. Data that survives a restart does the first: the
  process may die before the clearing ends.

Two addresses of the same server share one id, and moving between them is not a switch.
*Why:* a late answer that lands after the switch shows one account's data in another, and a token sent to the wrong host is a
leak. Both happen rarely and never in a test that uses one server, so each mechanism has its own test in the `network` component.

**KMP-05** — A client generated from an API description lives in **one** module of its own, and generated types never leave the **data
layer**: a service calls the generated API inside `ApiClient.exchange` and maps the answer to the feature's own models and sealed
results. The module takes its `HttpClient`, `Json` and base address from outside, on every call; it creates none. The description is a
copy in the repository with its source and version noted, generated code is build output and never edited, and any change to the
generator's templates is kept next to it with the reason. Before a generated client is used, and after every generator update, a test
proves what the compiler cannot:
- an enum value the app does not know decodes to a fallback, and an unknown field is ignored;
- an upload has the media type of the description and is **streamed**, not collected in memory;
- a date-time becomes `kotlin.time.Instant`;
- a non-2xx answer keeps its status and its error body.

*Why:* generated types change with the server and the generator; in one module that is one mapping to fix, spread over screens it is a
rewrite. The client from outside keeps credentials, the server switch and logging in one place (NET-02, KMP-04). The four checks are
not theoretical: with default settings, current generators for multiplatform crash on a new enum value and send a binary upload as
JSON, and both compile.

## 4. The iOS framework

**KMP-07** — `:shared` builds **one** framework, `Shared`, static, and it is the only Kotlin the Xcode project links.
Its public surface is deliberate:
- `:shared` compiles with `explicitApi()`; what Swift does not call is `internal`;
- the surface is small: the entry point that returns the root view controller, and what the app delegate must pass in
  or call;
- no `export(…)` of other modules. A module type reaches Swift only when a public declaration of `:shared` names it,
  and such a type gets a reason in KDoc;
- no other module declares a framework.
*Why:* two Kotlin frameworks in one app each carry their own runtime and their own copy of shared classes, so a
type from one is not the same type in the other. Everything public becomes Objective-C headers: a wide surface slows the
link, grows the binary and turns internal names into an API that Swift code starts to depend on.
