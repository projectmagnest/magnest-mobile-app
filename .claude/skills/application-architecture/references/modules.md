# Modules — layering, kernel, infra modules, the host, naming (component: architecture)

Spec: `.arch-spec/spec/specs/10-modules.md`. Golden rules in `SKILL.md`: MOD-01 (direction), MOD-08 (trio),
MOD-11 (no feature → feature edges), MOD-15 (one owner per environment value), MOD-22 (new-module checklist).
The feature trio itself (contract module, domain module, seams) is in the feature-trio reference.

Contents: 1. The graph · 2. Kernel modules · 3. Infra modules · 4. The host · 5. Naming · 6. Recipes

---

## 1. The graph

```
:androidApp ──▶ :shared (host) ──▶ :x-ui ──▶ :x-ui-api ──▶ :feature-api ──▶ :lib-common
                   │                │  └───▶ :x (domain) ─────────────────▶ :lib-common
                   │                └──────▶ :lib-ui ──▶ :feature-api, :lib-common   (exposed with api)
                   ├──▶ infra modules ──▶ :lib-common
                   └──▶ every module it aggregates, the domain modules included
:core-testing ──▶ :lib-common          (test source sets only)
```
Every module except `:androidApp` is Kotlin Multiplatform (Android + iOS). `:androidApp` is a thin Android application.

**MOD-02** — A module declares a dependency only on what it imports. `api(…)` is used only when a type of the
dependency appears in the module's own public signatures, and the build file comments why. *Why:* `api` leaks
compile classpaths upward; an undocumented `api` edge is the first step to a cycle.
<!-- origin: arch-spec MOD-02 -->

**MOD-03** — Core code never references an optional (Recommended) module. An optional component plugs in by
contributing to a DI set the host already consumes (`@ContributesIntoSet` + `@Multibinds`, DI-13) or through an installer
marker insert in the host. *Why:* every component must build on its own; a Core → optional edge makes the
optional module mandatory.
<!-- origin: arch-spec MOD-03 -->

How an optional module plugs into the host — the two seams in `:lib-ui` (package
`io.projectmagnest.libui.host`), both declared empty-safe with `@Multibinds` on the graph interfaces of `:shared`:

| Seam | Use for | Host side |
|---|---|---|
| HostExtension (`order`, lower = outer; `@Composable Wrap(navController, content)`) | host banners, navigation on session end, global notices | `AppNavHost` nests them around the screen-banner host, inside the chrome CompositionLocals |
| HostActivityObserver (Android only; a DefaultLifecycleObserver) | work bound to the single Activity's lifecycle (claiming a device while in front) | `MainActivity` hands its lifecycle to `SharedApp.observeActivity`, which registers each |

```kotlin
// in the OPTIONAL module — Core code never names it
@Inject
@ContributesIntoSet(AppScope::class)
class ConnectivityBannerExtension internal constructor(/* … */) : HostExtension
```

A `Wrap` calls `content` exactly once; leave gaps in `order` (10, 20, …). An optional **UI** feature is
registered through the host's `feature-registrations` marker (an installer insert), not through these seams.

## 2. Kernel modules

| Module | Holds | Must not hold |
|---|---|---|
| `:lib-common` | Reporter, Scopes, AppForegroundWatch, StartupTask / StartupReadiness, DispatcherProvider / TimeSource seams, UrlEncoder | Compose, UI, navigation |
| `:feature-api` | FeatureApi, FeaturesHolder, navigation types used by that contract (exposed with `api`) | Metro, Compose compiler, screens |
| `:lib-ui` | theme + tokens, UI kit, host-chrome controllers and `Set…` effects, BaseViewModel / ViewModelState, AppTransitions, nav-result helpers, preview annotations, host extension seams | any infra module or feature contract |
| `:core-testing` | runMainTest, TestDispatcherProvider, FakeTimeSource, recordReports | anything feature- or infra-specific |

**PRJ-MOD-01** — `:editing` holds the Compose parts that several features need to change content: the list of collections with the name field, the
choice between two texts, the question before leaving, the message with "Undo". It shows models of `:content` and holds no state of its own.
*Why:* features may not depend on each other (MOD-11), and `:lib-ui` may not know `:content` (MOD-06).
<!-- origin: project -->

**MOD-04** — `:lib-common` is the kernel: no Compose, no UI, no navigation. Its API is common code; it may use
platform APIs in `androidMain` / `iosMain` (system log, process lifecycle, monotonic clock) behind an interface
or an `expect` function, and Metro. *Why:* the honest boundary is "no UI", not "no platform": the kernel is
where a platform difference is hidden once, so that no feature has to.
<!-- origin: arch-spec MOD-04 -->

**MOD-05** — `:feature-api` holds only the feature contract and registry, the navigation/Compose types that
contract exposes, and `api(:lib-common)` for the UrlEncoder every route builder needs. No Metro, no Compose
compiler, no screens. *Why:* every contract module depends on it; anything heavier is compiled into all of them.
<!-- origin: arch-spec MOD-05 -->

**MOD-06** — `:lib-ui` is the Compose toolkit of both platforms; it exposes `:lib-common` and `:feature-api`
with `api` and never depends on an infra module or a feature contract. *Why:* a toolkit that sees infra couples
every screen to it; mappers between infra and UI belong to the host (MOD-16).
<!-- origin: arch-spec MOD-06 -->

**MOD-07** — `:core-testing` holds test doubles of kernel seams only, is common code consumed from `commonTest`
(or a platform test source set) only, and never appears in a main source set. *Why:* duplicated per-module fakes
drift; a test module on a runtime classpath ships test code.
<!-- origin: arch-spec MOD-07 -->

## 3. Infra modules

**MOD-13** — An infrastructure service (HTTP stack, session, connectivity, files, device storage, hardware
input) is a standalone single module with no UI. It owns mechanics only; exposes interfaces and contributes its
own implementations to the graph (DI-06); owns its own qualified client, `CoroutineScope` and dispatcher (DI-10,
DI-11); declares a no-default config class (MOD-15); and is consumed by domain modules and the host, never by a
kernel module. *Why:* isolated infra with its own clients stops one concern (token refresh) from leaking into
another (a health probe).
<!-- origin: arch-spec MOD-13 -->

## 4. The host

**MOD-14** — `:shared` is the composition root and the only module that sees every other one. It owns the graph of each
platform, the single NavHost (`AppNavHost`), feature registration, the shared startup (DI-14), host chrome, the host
shell ViewModel when one exists, environment config and cross-sibling bindings. It depends **directly** on every module
that contributes to the graph, a feature's domain `x` included. Its public API is one class per platform, SharedApp.

`:androidApp` stays thin: an Application that creates SharedApp once, the single Activity (`MainActivity`), the manifest,
signing. It registers no feature and declares no binding. Every dependency line of both says why the host needs it, in a
comment or by standing under a header that does.
*Why:* host-level outcomes (session end, access loss) are handled once, above every feature, for both platforms.
Metro reads contributions from direct dependencies: a missing line is a missing binding at best, a silently
absent set entry at worst.
<!-- origin: arch-spec MOD-14 -->

**MOD-16** — Code that needs two sibling modules at once (a mapper from an infra state to a kit model, an
adapter from one feature's port to another feature's API) lives in `:shared`. *Why:* the host is the only module
allowed to see both sides; anywhere else it creates the edge MOD-06 / MOD-11 forbid.
<!-- origin: arch-spec MOD-16 -->

**MOD-17** — A fake or diagnostic implementation that must never ship lives in its own module that a release
build does not contain. An Android-only one is wired with `debugImplementation` in `:androidApp` and handed to
SharedApp; a shared module has one variant, so `:shared` never depends on such a module. Release builds must
build without it. *Why:* a debug source set inside a shared module is easy to reference from main code by
accident; a separate module makes the release build prove the separation.
<!-- origin: arch-spec MOD-17 -->

## 5. Naming

**MOD-20** — Names and packages:

| Kind | Module | Package (= Android `namespace`) |
|---|---|---|
| shared host | `:shared` | `io.projectmagnest.shared` |
| Android app | `:androidApp` | `io.projectmagnest.app` |
| kernel | `:lib-common`, `:lib-ui`, `:feature-api`, `:core-testing` | `io.projectmagnest.libcommon`, `.libui`, `.featureapi`, `.coretesting` |
| feature trio | `x-ui-api`, `x-ui`, `x` (kebab-case) | `io.projectmagnest.<x>.ui.api`, `.ui`, `.domain` (`<x>` without dashes) |
| infra | network, auth, connectivity, … | `io.projectmagnest.<name>` |
| contract-only leaf | `y-api` | `io.projectmagnest.y.api` |

Generated resources are in `<package root>.<module name without dashes>.resources`. Routes are `"<x>/<screen>"`; result keys `"<x>.result.<name>"`. *Why:* package = namespace = module name makes
every class's owning module obvious from its import line.
<!-- origin: arch-spec MOD-20 -->

**MOD-21** — `settings.gradle.kts` has one `include(…)` per line, grouped by family (kernel, infra, each
feature trio) under comment headers; installer-managed lines stay inside the `arch-spec:includes` marker
block. *Why:* grouped includes are reviewable; the marker block lets components be installed idempotently.
<!-- origin: arch-spec MOD-21 -->

## 6. Recipes

**Add an infra module** (no installer component for it): create the module per MOD-22 with the
`.kmp.library` + `.kmp.metro` conventions (the `feature.*` role conventions are for feature-trio modules only); put interfaces at the package root, implementations
with an `internal` constructor contributing themselves; `…/di/Qualifiers.kt` and, for library types,
`…/di/<Name>Providers.kt`; a `data class <Name>Config` with no defaults; in `:shared`, provide the
config once and add a commented `implementation(project(":<name>"))`; add the module line to
`CLAUDE.md` and, if it carries rules, a reference file here (via skills-maintenance, capture).

**Check the direction** before adding a dependency: find the two modules in the graph above; the edge must
point down. If it points up or sideways, use a host seam (feature-trio reference) or move the code to the host
(MOD-16). Then run `./gradlew checkModuleGraph` (or `:<module>:checkModuleGraph`): the `foundation` conventions
register it on every module and fail with the rule id (MOD-01, MOD-07, MOD-09, MOD-10, MOD-11, MOD-19). It
classifies modules by name (MOD-20), so a module that breaks the naming rule is also misjudged — rename it
rather than working around the check. Never weaken `ModuleGraphRules` in `build-logic` to make a build pass;
a real exception is an ADR and a reviewed rule change.
