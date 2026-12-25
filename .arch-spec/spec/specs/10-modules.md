# 10 — Modules: layering, feature trio, infra modules, host seams (MOD)

Tier: **Core** (component `architecture`). Rules use RFC 2119 wording. Placeholders: `{{ROOT_PACKAGE}}`,
`{{APP_PACKAGE}}`, `{{CONVENTION_PREFIX}}` (see `installer/parameters.md`).

Contents: 1. Layering · 2. Kernel modules · 3. Feature trio · 4. Infra modules · 5. The host · 6. Seams between
siblings · 7. Naming and packages · 8. New-module checklist

The host is two modules: `:shared`, the host of both platforms (wiring, navigation, host chrome), and `:androidApp`, the
thin Android app on top of it. "The host" below means `:shared` unless a rule names `:androidApp`. Source sets and targets
are in `25-multiplatform.md`.

---

## 1. Layering and dependency direction

```
:androidApp ──▶ :shared
:shared (host) ─▶ :x-ui ──▶ :x-ui-api ──▶ :feature-api ──▶ :lib-common
   │             │  └───▶ :x (domain) ─────────────────────▶ :lib-common
   │             └──────▶ :lib-ui ──▶ :feature-api
   │                                  └──▶ :lib-common
   ├──▶ infra modules (:network, :auth, …) ──▶ :lib-common
   └──▶ every module it aggregates
:core-testing ──▶ :lib-common          (commonTest only)
```

**MOD-01** — Dependencies MUST point downward along the graph above and MUST NEVER be inverted: kernel modules
(`:lib-common`, `:feature-api`, `:lib-ui`) never depend on a feature or infra module; domain modules never
depend on UI modules; nothing depends on `:androidApp`, and only `:androidApp` depends on `:shared`.
The build enforces this rule, MOD-07, MOD-09, MOD-10, MOD-11 and MOD-19 with `checkModuleGraph` (BUILD-24).
*Why:* an inverted edge turns the kernel into a hub that recompiles with every feature and makes features
impossible to build or test alone.

**MOD-02** — A module MUST declare a dependency only on what it imports. Transitive exposure (`api(...)`) is
used only when a type of the dependency appears in the module's own public signatures, and the build file
comments why.
*Why:* `api` leaks compile classpaths upward; an undocumented `api` edge is the first step to a cycle.

**MOD-03** — Core code MUST NOT reference an optional (Recommended) module. An optional component integrates by
contributing into a DI set the host already consumes (`@ContributesIntoSet` + `@Multibinds`, see DI-13) or through an
installer marker insert in the host — never by a Core file importing it.
*Why:* every component must build on its own on top of its declared dependencies; a Core → optional edge makes
the optional module mandatory.

## 2. Kernel modules

**MOD-04** — `:lib-common` is the kernel: **no Compose, no UI, no navigation**. Its API is common code. It MAY use platform
APIs in `androidMain` and `iosMain` (the system log, the process lifecycle, the monotonic clock) behind an interface or an
`expect` function (KMP-01), and Metro. It holds `Reporter`, `Scopes`, `AppForegroundWatch`, the startup seams
(`StartupTask`, `StartupReadiness`), the `DispatcherProvider` / `TimeSource` seams and small pure utils such as
`UrlEncoder` (see `40-kernel.md`).
*Why:* the honest boundary is "no UI", not "no platform": the kernel is exactly where a platform difference is hidden once,
so that no feature has to.

**MOD-05** — `:feature-api` holds only the feature contract and registry (`FeatureApi`, `FeaturesHolder`) and
the navigation/Compose types that appear in that contract (exposed with `api`), plus `api(:lib-common)` for the
`UrlEncoder` every route builder needs. No Metro, no Compose compiler plugin, no screens.
*Why:* every `:x-ui-api` depends on it; anything heavier here is compiled into every contract module.

**MOD-06** — `:lib-ui` is the Compose toolkit of both platforms: theme and tokens, base UI kit, `BaseViewModel` /
`ViewModelState`, host-chrome controllers, navigation helpers (`AppTransitions`, `navigateAsRoot`, results). It exposes
`:lib-common` and `:feature-api` with `api`. It MUST NOT depend on any infra module or feature contract.
*Why:* a UI toolkit that sees infra (e.g. connectivity types) couples every screen to it; mappers between infra
and UI belong to the host (MOD-16).

**MOD-07** — `:core-testing` holds shared test fixtures for kernel seams (fake `DispatcherProvider`, fake `TimeSource`,
recording `Reporter.ExternalReporter`, `runMainTest`). It is common code, consumed from `commonTest` (or a platform test
source set) only, and MUST NEVER appear in a main source set. Detail lives in `70-testing.md`.
*Why:* duplicated per-module fakes drift; a test module on a runtime classpath ships test code.

## 3. The feature trio

**MOD-08** — Every feature `x` with UI MUST be three modules:

| Module | Package | Holds | Depends on |
|---|---|---|---|
| `:x-ui-api` | `{{ROOT_PACKAGE}}.x.ui.api` | marker `XFeatureApi : FeatureApi`, `object XRoutes`, small link/data types | `api(:feature-api)` only |
| `:x-ui` | `{{ROOT_PACKAGE}}.x.ui` | `XFeatureImpl`, screens, ViewModels, contracts, `composeResources` (strings, drawables) | `:lib-ui`, `:x-ui-api`, `:x` |
| `:x` | `{{ROOT_PACKAGE}}.x.domain` | interactors, models, services, DTOs, stores, its DI contributions | `:lib-common` (+ infra it uses) |

A trivial feature with no domain logic MAY omit `:x`.
*Why:* the host and sibling features need to navigate to `x` (routes, result keys) without compiling its UI or
domain; the contract module is tiny and stable, so editing a screen recompiles only `:x-ui` and `:shared`.

**MOD-09** — `:x-ui-api` is a multiplatform library built with the `{{CONVENTION_PREFIX}}.feature.api` convention only — the
library convention plus exactly one dependency, `api(project(":feature-api"))`, which also brings `UrlEncoder` for the route
builders; no Compose convention, no Metro. `:x-ui` uses `{{CONVENTION_PREFIX}}.feature.ui` and `:x` uses
`{{CONVENTION_PREFIX}}.feature.domain` (BUILD-03).
*Why:* a contract that pulls Compose or DI makes every consumer pay for it.

**MOD-10** — `:x` (domain) MUST NOT use Compose, `ViewModel`, lifecycle, or navigation types. It exposes
interfaces (interactor, service, store) that `:x-ui` fakes in tests, and returns feature-level sealed outcomes,
never HTTP types (see `60-data-and-errors.md`). Its DI contributions live in `:x`, on the implementations (DI-04).
*Why:* the ViewModel branches on outcomes only; keeping HTTP and persistence out of `:x-ui` keeps VM tests pure.

**MOD-11** — A `:x-ui` module MUST NOT depend on another feature's `:y-ui`, `:y`, or `:y-ui-api`. Navigation to
a sibling goes through host-supplied seams (MOD-18). `checkModuleGraph` fails the build on such an edge
(BUILD-24).
*Why:* with no edges between features, any feature builds and runs standalone, and the dependency graph stays a
star around the host instead of a mesh.

**MOD-12** — Package layout inside a trio:

```
:x-ui-api  …/x/ui/api/XFeatureApi.kt, XRoutes.kt, [XLink.kt]
:x-ui      …/x/ui/XFeatureImpl.kt
           …/x/ui/<screen>/XScreen.kt, XViewModel.kt, XViewModelContract.kt, components/*.kt
           …/x/ui/components/*.kt                      (shared within the feature)
:x         …/x/domain/XInteractor.kt                   (interface + Default impl)
           …/x/domain/model/XModels.kt
           …/x/domain/network/{XService, <Transport>XService, XMapper}.kt, dto/XDtos.kt
           …/x/domain/di/XProviders.kt                 (only for types that cannot be annotated, DI-06)
```
These paths are under `src/commonMain/kotlin`; a platform part goes to the same package in `androidMain` / `iosMain`.
Strings and drawables are in `src/commonMain/composeResources` of `:x-ui`.
*Why:* one predictable place per role lets an agent find and extend code without searching; the feature
template (`payload/architecture/feature-template/`) renders exactly this shape.

## 4. Infra modules

**MOD-13** — An infrastructure service (HTTP stack, session, connectivity, files, device storage, hardware input)
MUST be a standalone single module (`:network`, `:auth`, …) with **no UI**. It:
- owns mechanics only — clients, interceptors, stores, schedulers;
- exposes public interfaces and contributes its own implementations to the app graph (DI-06);
- owns its own qualified HTTP client, `CoroutineScope` and dispatcher (DI-10, DI-11), never borrowing another
  module's unqualified one;
- declares a **no-default config class** for environment values (MOD-15);
- is consumed by domain modules and the host, never by `:lib-common`, `:lib-ui` or `:feature-api`.
*Why:* infra changes rarely and is shared by many features; isolating it with its own clients prevents one
concern (e.g. token refresh) from leaking into another (e.g. a health probe).

## 5. The host (`:shared` and `:androidApp`)

**MOD-14** — `:shared` is the composition root and the only module allowed to see every other module. It owns: the
dependency graph of each platform (DI-01), the single `NavHost`, feature registration, the shared startup (DI-14), host
chrome, the host shell ViewModel (session end, global notices, connectivity banner), and the DI contributions for environment
config and cross-sibling bindings. It MUST depend **directly** on every module that contributes to the graph, a feature's
domain `:x` included. Its public API is one class per platform, `SharedApp`; everything else is `internal`.

`:androidApp` stays thin: an `Application` that creates `SharedApp` once, the single Activity, the manifest, signing. It
registers no feature and declares no binding. Every dependency line of both modules says why the host needs it, in a comment
or by standing under a header that does.
*Why:* host-level outcomes (session death, access loss) must be handled once, above every feature, and for both platforms.
Metro reads contributions from direct dependencies: a missing line shows up as a missing binding at best and as a silently
absent set entry at worst.

**MOD-15** — **Environment configuration has exactly one owner.** Infra modules declare a config class with no
default values (`ConnectivityConfig(healthPath)`) or leave an interface unbound (`ServerProvider`). Each environment value is
set in **exactly one place**: the app module of the platform, which passes it to `SharedApp` (shared modules have no build
type and no `BuildConfig`, BUILD-23), or, for an optional component that Core must not know, that component's own contribution
in `:shared`. No Kotlin default, and no second copy anywhere. Tuning values that are not environment (timeouts, lead times)
MAY be defaulted by the owning module; values the host must shrink in tests are injected configs too.
*Why:* a default URL inside a library silently points a release build at the wrong environment; a missing
binding instead fails the build.

**MOD-16** — Code that needs two sibling modules at once (a mapper from an infra state to a UI-kit model, an
adapter from one feature's port to another feature's API) MUST live in `:shared`.
*Why:* `:shared` is the only module that may see both sides; putting the mapper in either side creates the very
edge MOD-06/MOD-11 forbid.

**MOD-17** — A fake or diagnostic implementation that must never ship (an adb-driven input driver, a debug menu
backend) lives in its own module that a release build does not contain. An Android-only one is wired with
`debugImplementation` in `:androidApp` and handed to `SharedApp`; a shared module has one variant, so `:shared` MUST NOT
depend on such a module. Release builds MUST build without it.
*Why:* a debug-only source set inside a shared module is easy to reference from main code by accident; a
separate module makes the release build prove the separation.

## 6. Seams between siblings

**MOD-18** — Cross-feature navigation uses **host-supplied seams**: `XFeatureImpl` declares nullable
constructor parameters with `null` defaults, and `:shared` fills them when it registers features.

| Seam | Type | Example |
|---|---|---|
| fixed route | `String?` | `homeRoute: String? = null` |
| route builder | `((id: String) -> String)?` | `detailsRoute = DetailsRoutes::details` |
| result key the sibling writes | `String?` | `itemGoneResultKey = ListRoutes.RESULT_ITEM_GONE` |
| route + key bundle | small data class in the **caller's** `:x-ui-api` | `data class CaptureLink(val route: (String) -> String, val resultKey: String)` |

```kotlin
// :shared — FeatureRegistrations.kt, registerFeatures()
ListFeatureImpl(detailsRoute = DetailsRoutes::details).addToRegistry()
DetailsFeatureImpl(itemGoneResultKey = ListRoutes.RESULT_ITEM_GONE).addToRegistry()
```
A `null` seam MUST leave the action inert (or route to a local stub destination), never crash. Route and result
key that form one contract travel together in one link type.
*Why:* a compile dependency between two `:x-ui` modules would invert the module rules; nullable seams keep each
feature runnable alone and keep the caller ignorant of the callee's vocabulary.

**MOD-19** — Sibling **domain** modules never depend on each other. When `:a` must trigger something in `:b`,
`:a` declares its **own** tiny port (`fun interface ListInvalidator { suspend fun invalidate() }`), leaves it
unbound (and says so in the port's KDoc), and `:shared` binds it to `:b`'s API with a contribution of its own.
Two features needing the same capability declare two ports.
*Why:* a shared port would have to live somewhere both can see — exactly the dependency the rules forbid; a
per-consumer port also documents what each feature actually needs.

## 7. Naming and packages

**MOD-20** — Names:

| Kind | Module | Package |
|---|---|---|
| shared host | `:shared` | `{{ROOT_PACKAGE}}.shared` |
| Android app | `:androidApp` | `{{APP_PACKAGE}}` |
| kernel | `:lib-common`, `:lib-ui`, `:feature-api`, `:core-testing` | `{{ROOT_PACKAGE}}.libcommon`, `.libui`, `.featureapi`, `.coretesting` |
| feature trio | `:x-ui-api`, `:x-ui`, `:x` (kebab-case `x`) | `{{ROOT_PACKAGE}}.<x>.ui.api`, `.ui`, `.domain` (`<x>` lowercase, no dashes) |
| infra | `:network`, `:auth`, `:connectivity`, … | `{{ROOT_PACKAGE}}.network`, … |
| contract-only leaf | `:y-api` | `{{ROOT_PACKAGE}}.y.api` |

The Android `namespace` equals the package. Generated resources are in `<package root>.<module name without dashes>.resources`. Route strings use `"<x>/<screen>"`; result keys use
`"<x>.result.<name>"`.
*Why:* package == namespace == module name makes every class's owning module obvious from its import line.

**MOD-21** — `settings.gradle.kts` lists one `include(...)` per line, grouped by family (kernel, infra, each
feature trio) under a comment header; installer-managed lines stay inside the
`// <arch-spec:includes>` … `// </arch-spec:includes>` marker block.
*Why:* grouped includes are reviewable; the marker block lets components be installed and re-installed
idempotently.

## 8. New-module checklist

**MOD-22** — Every new module MUST have, in the same change:
1. `build.gradle.kts` applying conventions only — the `{{CONVENTION_PREFIX}}.feature.*` role convention for a
   feature-trio module, `{{CONVENTION_PREFIX}}.kmp.*` otherwise (no inline Android config or baseline edge that
   a convention owns, see `20-build-system.md`), `namespace` per MOD-20;
2. no Android manifest, unless the module declares a component or a permission (then `src/androidMain/`);
3. an `include(...)` in `settings.gradle.kts` (MOD-21);
4. a `.gitignore` containing `/build`;
5. the `{{CONVENTION_PREFIX}}.kmp.metro` convention if it declares any `@Inject` / `@Contributes…` type (DI-05;
   `feature.ui` and `feature.domain` include it);
6. an entry in the project's module table (CLAUDE.md / architecture skill) and, if the host consumes it, a
   commented dependency line in `shared/build.gradle.kts`;
7. unit tests for every non-trivial class (`70-testing.md`).
*Why:* each missing item fails late and confusingly (build output committed, a binding that is never contributed, an agent
not knowing the module exists).
